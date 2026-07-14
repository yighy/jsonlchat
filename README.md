<p align=center><image src="app/src/main/ic_launcher-playstore.png" height="200" /></p>
<h1 align="center">JSONL Chat</h1>
<p align="center">Android chat app where conversations are plain JSONL files</p>
<p align="center">
  <a href="https://github.com/yighy/jsonlchat/releases">
    <img src="https://img.shields.io/github/v/release/yighy/jsonlchat?style=for-the-badge&logo=GitHub&include_prereleases" alt="GitHub release" />
  </a>
</p>

<p align=center>
<image src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" height="512"/>
<image src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" height="512"/>
<image src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" height="512"/>

---

## 💡 Overview

A minimal Android chat app where **conversations are plain JSONL files** in a folder you choose. Anything that can append a line of JSON to a file can talk to you: a script, an AI agent, a cron job, another device through a synced folder (Syncthing, Nextcloud…).

No account, no server, no network permission. Just files.

## 🎯 How it works

Each conversation is a `.jsonl` file ([JSON Lines](https://jsonlines.org/)) in your workspace folder — one message object per line:

```
{"id":"5f1c9a2e-3b7d-4c8f-9e0a-1d2b3c4d5e6f","user":"Alice","message":"Hello!","timestamp":"2026-07-11T14:32:05"}
{"id":"7a2d0b3f-4c8e-5d9f-0a1b-2c3d4e5f6a7b","user":"Guest","message":"Hi Alice","timestamp":"2026-07-11T14:33:12"}
```

| Field | Description |
|---|---|
| `id` | Unique message id (UUID recommended) |
| `user` | Sender display name |
| `message` | Message body |
| `timestamp` | Local date-time, ISO format `yyyy-MM-dd'T'HH:mm:ss` |

The app watches the folder and notifies you when a message from someone else appears. To reply from another program, **append one line** — that's the whole protocol.

## ✨ Features

- **Scoped folder access (SAF)** — you pick the workspace folder once through the system picker
- **Notifications with inline reply** — answer directly from the notification shade, full conversation history in the notification
- **Adaptive polling** — a foreground service checks the folder for changes (configurable: 1–15 s while the app is open, 5–120 s in the background) and never wakes the device from sleep
- **Instant push** — writers on the same device can broadcast `com.yighy.jsonlchat.POKE` after appending to skip the wait for the next poll tick; can be turned off in Settings
- **Material 3 Expressive UI** — dynamic color (Material You), light/dark/system theme, themed monochrome icon, list-detail layout on tablets and foldables
- **Message history cap** — optionally keep only the last N messages per conversation (trimming runs lazily, ~20% past the limit, so appends stay cheap)

## Getting started

1. Install the APK (see [Building](#building)) on Android 12+.
2. On first launch, pick (or create) your workspace folder.
3. Create a conversation in the app, or drop a `.jsonl` file into the folder.
4. Point your script / agent / sync tool at the same folder and start appending lines.

### Writing messages from a script

```bash
FILE="/path/to/workspace/general.jsonl"
printf '{"id":"%s","user":"bot","message":"Hello World!","timestamp":"%s"}\n' \
       "$(uuidgen)" "$(date +%Y-%m-%dT%H:%M:%S)" >> "$FILE"
```

Appends of a single line are effectively atomic — no temp file or locking needed.

### Instant push (same-device writers)

Messages normally show up on the next poll tick. If your script runs on the same device (e.g. in [Termux](https://termux.dev/)), it can tell the app to check right away by sending a broadcast after each append:

```bash
am broadcast -a com.yighy.jsonlchat.POKE -p com.yighy.jsonlchat
```

The broadcast just triggers an immediate poll — the regular sync intervals keep running as a fallback, so a lost poke only costs one tick of latency. The feature can be toggled in **Settings → Sync frequency → Instant push** (on by default). With instant push doing the heavy lifting, you can raise the poll intervals to save battery.

### Watching a conversation from a terminal

```bash
tail -f general.jsonl | jq -r '"\(.user): \(.message)"'
```

## 🛠️ Building

Requirements: JDK 17+, Android SDK 37.

```bash
./gradlew assembleDebug
```

For a signed release build, create `keystore.properties` at the project root.

```properties
storeFile=../your-release-key.jks
storePassword=…
keyAlias=…
keyPassword=…
```

Then:

```bash
./gradlew assembleRelease
```

Without `keystore.properties`, the release build falls back to an unsigned APK.

## 👩‍💻 Tech Stack

- Kotlin, Jetpack Compose (Material 3 Expressive), Navigation 3, adaptive layouts
- DataStore for preferences, kotlinx-serialization for the message format
- Storage Access Framework (`DocumentsContract`) for all file I/O
- Foreground service (`dataSync`) for background monitoring

## Limitations

- Polling means a few seconds of latency (by design — it's what keeps battery usage negligible); same-device writers can avoid it with the [instant push broadcast](#instant-push-same-device-writers)
- No message editing or deletion from the app (edit the JSONL file directly).
- Timestamps carry no timezone; ordering across devices in different timezones is best-effort

## License

This project is licensed under the [GNU General Public License v3.0](LICENSE).
