### Hand Gesture Recognition
- 👊 Closed Fist: Reads all notifications aloud
- ✌️ Victory Sign: Provides short image descriptions
- 🖐️ Open Palm: Provides detailed image descriptions

## 📱 Android App Structure

### Core Components

#### `MainActivity.java`
- Camera Management: CameraX integration for real-time video capture
- Gesture Recognition: MediaPipe integration for hand gesture detection
- API Communication: OkHttp client for backend requests
- Audio Output**: Text-to-Speech implementation
- Camera Switching: Dynamic front/back camera switching

#### `MyNotificationListener.java`
- Notification Service: Extends NotificationListenerService
- Data Collection: Captures and stores device notifications
- Permission Handling: Manages notification access permissions

### Key Technologies
- CameraX: Modern camera API for Android
- MediaPipe: Google's ML framework for gesture recognition
- OkHttp: HTTP client for API communication
- Text-to-Speech: Android TTS for audio feedback

## 🖥️ Backend Server

### `main.py` - FastAPI Backend

#### Endpoints

##### `POST /notifications`
- Purpose: Summarizes device notifications
- Input: Concatenated notification strings
- Process: Sends to Claude AI for summarization
- Output: Natural language summary

##### `POST /describe`
- Purpose: Describes images captured by camera
- Input: Image file + description type (short/long)
- Process: Sends image to Claude AI for analysis
- Output: Image description in natural language

#### AWS Integration
- Service: AWS Bedrock
- Model: Claude 3 Haiku (`anthropic.claude-3-haiku-20240307-v1:0`)
- SDK: boto3 for Python
- Authentication: AWS credentials configuration


## 📋 Prerequisites

### Android App
- Android Studio
- Android SDK (API level 21+)
- Camera permissions
- Notification listener permissions

### Backend Server
- Python 3.8+
- AWS Account with Bedrock access
- AWS credentials configured

## 🚀 Installation & Setup

### 1. Clone Repository
```bash
git clone https://github.com/Stavanshah20/helping-hand.git
cd helping-hand
```

### 2. Android App Setup
```bash
# Open in Android Studio
# Build and install on device
# Grant camera and notification permissions
```

### 3. Backend Setup
```bash
# Install dependencies
pip install fastapi uvicorn boto3 python-multipart

# Configure AWS credentials
export AWS_ACCESS_KEY_ID="your_access_key"
export AWS_SECRET_ACCESS_KEY="your_secret_key"

# Run server
uvicorn main:app --host 0.0.0.0 --port 8000
```

### 4. Configuration
- Update server URL in `MainActivity.java`
- Configure AWS credentials in `main.py`
- Ensure device and server are on same network

## 📖 Usage

1. Launch App: Open Helping Hand on Android device
2. Grant Permissions: Allow camera and notification access
3. Show Gestures: Use hand gestures in front of camera
   - Closed fist for notifications
   - Victory sign for short descriptions
   - Open palm for detailed descriptions
4. Listen: App speaks results through TTS
