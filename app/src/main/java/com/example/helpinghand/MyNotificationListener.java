package com.example.helpinghand;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

public class MyNotificationListener extends NotificationListenerService {

    private static final String TAG = "NotifListener";
    private static final List<String> notificationsList = new ArrayList<>();

    /** ----------------------------------------------------------
     * 1) Called when user grants Notification Listener permission
     *    → We fetch ALL ALREADY PRESENT notifications
     * ---------------------------------------------------------- */
    @Override
    public void onListenerConnected() {
        super.onListenerConnected();

        try {
            StatusBarNotification[] active = getActiveNotifications();

            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    saveNotification(sbn);
                }
            }

            Log.d(TAG, "Loaded existing notifications: " + notificationsList.size());

        } catch (Exception e) {
            Log.e(TAG, "Error loading existing notifications", e);
        }
    }

    /** ----------------------------------------------------------
     * 2) Called for every NEW notification posted
     * ---------------------------------------------------------- */
    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        saveNotification(sbn);
    }

    /** ----------------------------------------------------------
     * Helper: Build and save notification fields
     * ---------------------------------------------------------- */
    private void saveNotification(StatusBarNotification sbn) {

        String packageName = sbn.getPackageName();

        CharSequence titleCS = sbn.getNotification().extras.getCharSequence("android.title");
        CharSequence textCS = sbn.getNotification().extras.getCharSequence("android.text");

        String title = titleCS != null ? titleCS.toString() : "";
        String text = textCS != null ? textCS.toString() : "";

        String notif =
                "App: " + packageName +
                        "\nTitle: " + title +
                        "\nText: " + text;

        notificationsList.add(notif);

        Log.d(TAG, "Saved notification:\n" + notif);
    }

    /** ----------------------------------------------------------
     * Public getter for MainActivity
     * ---------------------------------------------------------- */
    public static List<String> getNotifications() {
        return new ArrayList<>(notificationsList);
    }
}

