package com.example.helpinghand;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer;
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizerResult;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;



public class MainActivity extends AppCompatActivity {

    private static final int REQ_CAMERA = 101;

    private PreviewView previewView;
    private TextView txtGesture;

    private GestureRecognizer gestureRecognizer;
    private ExecutorService cameraExecutor;
    private ImageAnalysis analysis;

    private TextToSpeech tts;

    // Camera control
    private boolean useBackCamera = false;

    // For notifications
    private boolean gestureProcessing = false;

    // For /describe
    private String pendingDescribeType = null;
    private boolean captureReady = false;     // becomes true after 3 sec delay
    private boolean captureDone = false;      // prevents sending multiple frames

    private static final String NOTIF_URL    = "http://172.24.20.200:8000/notifications";
    private static final String DESCRIBE_URL = "http://172.24.20.200:8000/describe";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        previewView = findViewById(R.id.cameraPreview);
        txtGesture = findViewById(R.id.txtGesture);

        cameraExecutor = Executors.newSingleThreadExecutor();

        if (!isNotificationServiceEnabled()) {
            Toast.makeText(this, "Enable notification access", Toast.LENGTH_LONG).show();
            startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        }

        initTTS();

        if (checkSelfPermission(Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {

            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);

        } else {
            initGestureRecognizer();
            startCamera();
        }
    }


    private boolean isNotificationServiceEnabled() {
        String flat = Settings.Secure.getString(
                getContentResolver(),
                "enabled_notification_listeners"
        );
        return flat != null && flat.contains(getPackageName());
    }


    private void initTTS() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS)
                tts.setLanguage(Locale.US);
        });
    }


    private void speak(String text) {

        tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
            @Override public void onStart(String id) {}

            @Override public void onDone(String id) {
                gestureProcessing = false;
                pendingDescribeType = null;
                captureReady = false;
                captureDone = false;
                useBackCamera = false;
                restartCamera();
            }

            @Override public void onError(String id) {
                gestureProcessing = false;
                pendingDescribeType = null;
                captureReady = false;
                captureDone = false;
                useBackCamera = false;
                restartCamera();
            }
        });

        runOnUiThread(() -> {
            txtGesture.setText(text);
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "DONE_ID");
        });
    }


    private void initGestureRecognizer() {
        try {
            BaseOptions baseOptions =
                    BaseOptions.builder()
                            .setModelAssetPath("gesture_recognizer.task")
                            .build();

            GestureRecognizer.GestureRecognizerOptions options =
                    GestureRecognizer.GestureRecognizerOptions.builder()
                            .setBaseOptions(baseOptions)
                            .setRunningMode(RunningMode.IMAGE)
                            .build();

            gestureRecognizer = GestureRecognizer.createFromOptions(this, options);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }


    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                ProcessCameraProvider.getInstance(this);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            cameraProviderFuture.addListener(() -> {
                try {

                    ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                    Preview preview = new Preview.Builder().build();
                    preview.setSurfaceProvider(previewView.getSurfaceProvider());

                    analysis =
                            new ImageAnalysis.Builder()
                                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build();

                    analysis.setAnalyzer(cameraExecutor, this::analyzeImage);

                    CameraSelector selector =
                            new CameraSelector.Builder()
                                    .requireLensFacing(
                                            useBackCamera ?
                                                    CameraSelector.LENS_FACING_BACK :
                                                    CameraSelector.LENS_FACING_FRONT
                                    )
                                    .build();

                    cameraProvider.unbindAll();
                    cameraProvider.bindToLifecycle(this, selector, preview, analysis);

                } catch (Exception e) {
                    e.printStackTrace();
                }

            }, getMainExecutor());
        }
    }


    private void restartCamera() {
        startCamera();
    }



    private void analyzeImage(ImageProxy image) {
        try {

            if (gestureRecognizer == null) {
                image.close();
                return;
            }

            // *** If we are processing notifications → ignore frames
            if (gestureProcessing && pendingDescribeType == null) {
                image.close();
                return;
            }

            // *** If waiting for /describe capture
            if (pendingDescribeType != null) {

                // Wait for 3 seconds
                if (!captureReady) {
                    image.close();
                    return;
                }

                // Capture only once
                if (!captureDone) {
                    captureDone = true;
                    captureFrameForDescribe(image, pendingDescribeType);
                } else {
                    image.close();
                }
                return;
            }


            // Normal gesture detection
            int width = image.getWidth();
            int height = image.getHeight();

            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bitmap.copyPixelsFromBuffer(image.getPlanes()[0].getBuffer());

            int rotation = image.getImageInfo().getRotationDegrees();
            Bitmap rotated = bitmap;

            if (rotation != 0) {
                Matrix m = new Matrix();
                m.postRotate(rotation);
                rotated = Bitmap.createBitmap(bitmap, 0, 0, width, height, m, true);
                bitmap.recycle();
            }

            MPImage mpImage = new BitmapImageBuilder(rotated).build();
            GestureRecognizerResult result = gestureRecognizer.recognize(mpImage);

            rotated.recycle();
            image.close();

            if (result.gestures().isEmpty()) return;

            String gesture = result.gestures().get(0).get(0).categoryName();
            float score = result.gestures().get(0).get(0).score();

            if (score < 0.50f) return;


            // -------------------------
            // CLOSED FIST → Notifications
            // -------------------------
            if (gesture.equals("Closed_Fist")) {
                gestureProcessing = true;
                runOnUiThread(() ->
                        txtGesture.setText("Closed Fist → Reading notifications..."));
                sendNotifications();
                return;
            }


            // -------------------------
            // VICTORY → Short description
            // -------------------------
            if (gesture.equals("Victory")) {

                gestureProcessing = true;
                pendingDescribeType = "short";
                captureReady = false;
                captureDone = false;

                useBackCamera = true;
                restartCamera();

                runOnUiThread(() ->
                        txtGesture.setText("Victory → capturing in 3 seconds..."));

                // Enable capture after 3 sec
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    captureReady = true;
                }, 3000);

                return;
            }

            // -------------------------
            // OPEN PALM → Long description
            // -------------------------
            if (gesture.equals("Open_Palm")) {

                gestureProcessing = true;
                pendingDescribeType = "long";
                captureReady = false;
                captureDone = false;

                useBackCamera = true;
                restartCamera();

                runOnUiThread(() ->
                        txtGesture.setText("Open Palm → capturing in 3 seconds..."));

                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    captureReady = true;
                }, 3000);

                return;
            }


            // Normal UI
            runOnUiThread(() -> txtGesture.setText("Gesture: " + gesture));

        } catch (Exception e) {
            e.printStackTrace();
            image.close();
        }
    }



    private void captureFrameForDescribe(ImageProxy image, String type) {
        try {
            int width = image.getWidth();
            int height = image.getHeight();

            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bitmap.copyPixelsFromBuffer(image.getPlanes()[0].getBuffer());

            int rotation = image.getImageInfo().getRotationDegrees();
            Bitmap rotated = bitmap;

            if (rotation != 0) {
                Matrix m = new Matrix();
                m.postRotate(rotation);
                rotated = Bitmap.createBitmap(bitmap, 0, 0, width, height, m, true);
                bitmap.recycle();
            }

            ByteArrayOutputStream stream = new ByteArrayOutputStream();
            rotated.compress(Bitmap.CompressFormat.JPEG, 90, stream);
            byte[] bytes = stream.toByteArray();

            rotated.recycle();
            image.close();

            sendDescribe(bytes, type);

        } catch (Exception e) {
            e.printStackTrace();
            image.close();
            gestureProcessing = false;
            pendingDescribeType = null;
            captureReady = false;
            captureDone = false;
            useBackCamera = false;
            restartCamera();
        }
    }


    private void sendDescribe(byte[] imgBytes, String type) {

        OkHttpClient client = new OkHttpClient();

        RequestBody body = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("type", type)
                .addFormDataPart("image", "photo.jpg",
                        RequestBody.create(imgBytes, MediaType.parse("image/jpeg")))
                .build();

        Request request = new Request.Builder()
                .url(DESCRIBE_URL)
                .post(body)
                .build();

        client.newCall(request).enqueue(new Callback() {

            @Override public void onFailure(Call call, IOException e) {
                speak("Failed to send the image.");
            }

            @Override public void onResponse(Call call, Response response) throws IOException {
                String json = response.body().string();
                response.close();

                speak(extractDescription(json));
            }
        });
    }


    private String extractDescription(String json) {
        try {
            JSONObject obj = new JSONObject(json);
            return obj.getString("description");
        } catch (Exception e) {
            return "Unable to read description.";
        }
    }


    private void sendNotifications() {
        List<String> list = MyNotificationListener.getNotifications();

        if (list.isEmpty()) {
            speak("There are no notifications.");
            return;
        }

        String payload = String.join("\n\n-----\n\n", list);

        OkHttpClient client = new OkHttpClient();

        RequestBody body =
                new MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart("data", payload)
                        .build();

        Request req =
                new Request.Builder()
                        .url(NOTIF_URL)
                        .post(body)
                        .build();

        client.newCall(req).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException e) {
                speak("Failed to send notifications.");
            }

            @Override public void onResponse(Call call, Response resp) throws IOException {
                String json = resp.body().string();
                resp.close();
                speak(extractNotifSummary(json));
            }
        });
    }

    private String extractNotifSummary(String json) {
        try {
            JSONObject obj = new JSONObject(json);
            return obj.getString("summary");
        } catch (Exception e) {
            return "Unable to read summary.";
        }
    }


    @Override
    public void onRequestPermissionsResult(
            int requestCode, @NonNull String[] permissions,
            @NonNull int[] grantResults) {

        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQ_CAMERA &&
                grantResults.length > 0 &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {

            initGestureRecognizer();
            startCamera();
        }
    }


    @Override
    protected void onDestroy() {
        super.onDestroy();

        if (gestureRecognizer != null)
            gestureRecognizer.close();

        if (tts != null)
            tts.shutdown();

        if (cameraExecutor != null)
            cameraExecutor.shutdown();
    }
}