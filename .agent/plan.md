# Project Plan

Create a native Android application using Kotlin and Jetpack Compose, strictly following the Material 3 Expressive design guidelines. The app language must be English.

Data & Storage:
- The app synchronizes data using local JSON files.
- On the first launch, use the Android Storage Access Framework (SAF) to prompt the user to select a local document folder.
- Each JSON file in that folder represents a single conversation channel. The file name is the channel name.
- JSON structure for each file is an array of messages: [{"id": string, "user": string, "message": string, "timestamp": string}].

Core Features:
- Load and list all available JSON conversations from the selected folder.
- Allow the user to create a new conversation (creates a new JSON file).
- In the chat view, allow the user to change the sender's name on the fly before sending a message (for simulation).
- Include a Settings screen to:
    - Toggle between Dark and Light mode (or support dynamic Material You theming).
    - Define a "Default User" name.

Real-Time & Notification Logic:
- Implement an Android Foreground Service using a FileObserver to watch the selected folder for changes in real-time, even when the app is in the background.
- When a new message is added to a JSON file:
    - If the sender is NOT the "Default User", trigger a system Notification with a direct reply action (RemoteInput).
    - Replying via the notification automatically appends the message under the "Default User" identity.
    - Do NOT trigger notifications for messages written by the "Default User" (ignore own writes).

## Project Brief

# Project Brief: JSON Chat Simulator

A native Android application designed to simulate and
 manage chat conversations using local JSON files. The app focuses on real-time file monitoring and flexible sender simulation within a Material 3
 Expressive interface.

## Features

*   **Local Conversation Management**: Use Android Storage Access Framework (SAF) to select
 a workspace folder where each JSON file acts as a unique chat channel.
*   **Real-Time Sync & Background
 Monitoring**: A dedicated Foreground Service with `FileObserver` watches for file changes, ensuring the UI and notifications stay in sync with
 manual file edits.
*   **Dynamic Identity Simulation**: A chat interface that allows users to change their sender name on-
the-fly and supports "Direct Reply" from system notifications.
*   **Material 3 Adaptive UI**: A
 responsive layout that adapts to different screen sizes, featuring dynamic theming and a centralized settings hub for user preferences.

## High
-Level Technical Stack

*   **Language & UI**: Kotlin and **Jetpack Compose** following Material 3 Expressive design patterns
.
*   **Navigation**: **Jetpack Navigation 3** for state-driven, type-safe app flow
.
*   **Adaptive Strategy**: **Compose Material Adaptive** library for optimized layouts across mobile and large-screen devices.

*   **Concurrency**: **Kotlin Coroutines and Flow** for non-blocking file I/O and reactive data updates
.
*   **Storage**: **Storage Access Framework (SAF)** for scoped directory access and **Moshi/Kotlinx Serialization**
 for JSON parsing.
*   **System Integration**: **Foreground Service** for persistent background observation and **NotificationCompat** with `Remote
Input` for interactive messaging.

## Implementation Steps
**Total Duration:** 48m 53s

### Task_1_Foundation_Data: Setup Foundation & Data Layer. Includes M3 theme (vibrant), SAF folder selection, DataStore for settings, and JSON message models with serialization logic.
- **Status:** COMPLETED
- **Updates:** Implemented vibrant M3 theme, data models (Message, Channel), DataStore for settings (folder URI, default user), and JSON serialization. Set up SAF folder selection logic and basic Navigation 3 structure.
- **Acceptance Criteria:**
  - M3 vibrant color scheme and theme implemented
  - SAF folder picker working and URI saved in DataStore
  - Message and Channel data models defined
  - JSON serialization helper ready

### Task_2_UI_Navigation: Implement Navigation & UI Screens. Setup Navigation 3, Conversation List screen (create/list files), Chat screen (dynamic sender, message log), and Settings screen.
- **Status:** COMPLETED
- **Updates:** Fixed crash in MainActivity (backStack navigation) and UI hang in ChannelListScreen. Improved real-time sync via singleton repository and optimized ContentObserver for SAF. Finalized Edge-to-Edge and M3 polish.
- **Acceptance Criteria:**
  - Navigation 3 setup
  - Conversation List screen lists JSON files and creates new ones
  - Chat screen displays messages and allows changing sender name
  - Settings screen toggles themes and saves Default User
- **Duration:** 5m 44s

### Task_3_Service_Notifications: Implement Real-time Sync & Notifications. Build Foreground Service with FileObserver. Handle background updates and notifications with Direct Reply for incoming messages.
- **Status:** COMPLETED
- **Updates:** Implemented ChatMonitorService (Foreground Service) to watch the SAF folder. Handled real-time message detection, background notifications with Direct Reply (RemoteInput), and UI synchronization via a shared repository. Ensured Android 13+ permission handling.
- **Acceptance Criteria:**
  - Foreground Service starts when folder is selected
  - FileObserver detects changes in the folder and updates UI
  - Notifications trigger for new messages (ignoring Default User writes)
  - Direct Reply appends message to JSON file correctly
- **Duration:** 7m 5s

### Task_4_Polish_Verification: App Icon, Edge-to-Edge & Final Verification. Create adaptive icon, ensure full edge-to-edge support, and perform final run to verify SAF, Chat, and Notification logic.
- **Status:** COMPLETED
- **Updates:** Fixed keyboard overlap issue in Chat Screen by implementing imePadding() and ensuring windowSoftInputMode="adjustResize". This ensures the typing area remains visible above the keyboard. Verified by coder_agent.
- **Acceptance Criteria:**
  - Adaptive app icon created
  - Edge-to-edge display active
  - App builds and runs without crashes
  - All core features (SAF, Chat, Notifications) verified
- **Duration:** 36m 4s

