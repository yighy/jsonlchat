<p align=center><image src="app/src/main/ic_launcher-playstore.png" height="200" /></p>
<h1 align="center">JSONL Chat</h1>
<p align="center">Android chat app where conversations are plain JSONL files</p>
<p align="center">
  <a href="https://github.com/yighy/jsonlchat/releases">
    <img src="https://img.shields.io/github/v/release/yighy/jsonlchat?style=for-the-badge&logo=GitHub&include_prereleases" alt="GitHub release" />
  </a>
</p>

<p align=center>
<image src="assets/phoneScreenshots/1.png" height="512"/>
<image src="assets/phoneScreenshots/2.png" height="512"/>
<image src="assets/phoneScreenshots/3.png" height="512"/>

---

## Overview

A minimal Android chat app where **conversations are plain JSONL files** in a folder you choose. Anything that can append a line of JSON to a file can talk to you: a script, an AI agent, a cron job, another device through a synced folder (Syncthing, Nextcloud…).

No account, no server, no network permission. Just files.

## How it works

Each conversation is a `.jsonl` file ([JSON Lines](https://jsonlines.org/)) in your workspace folder — one object per line:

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
| `replyTo` | Optional: the id of the message it replies to, which the app quotes |

A reaction is a line of its own, without `message`, so that a program that knows nothing of them skips it:

```
{"id":"c3…","user":"Guest","reaction":"👍","to":"5f1c9a2e-3b7d-4c8f-9e0a-1d2b3c4d5e6f","timestamp":"2026-07-11T14:33:40"}
```

`to` is the id of the message. Everyone has one reaction per message, the last one; an empty `reaction` takes it back.

The app watches the folder and notifies you when a message from someone else appears. To reply from another program, **append one line** — that's the whole protocol.

## Features

- **Scoped folder access (SAF)** — you pick the workspace folder once through the system picker
- **Reactions and replies** — long-press a message to put an emoji on it, swipe it to reply to that one
- **Notifications with inline reply** — answer directly from the notification shade, full conversation history in the notification
- **Scripts launched by the app** — tie a conversation to a command, and the app runs it in [Termux](https://termux.dev/) when you write, or now and then to let it speak first ([how](#letting-the-app-run-your-script))
- **Nothing running in the background** — no permanent service or notification: the app is woken by a broadcast from your script, and otherwise looks at the folder about every 15 minutes
- **Instant push** — writers on the same device can broadcast `com.yighy.jsonlchat.POKE` after appending, even with the app closed
- **Material 3 Expressive** — message bubbles grouped by burst, unread badges, shapes that morph while an answer is being written, spring animations; dynamic color (Material You), light/dark/system theme, list-detail layout on tablets and foldables
- **English and French**
- **Message history cap** — optionally keep only the last 5,000, 1,000 or 500 messages of each conversation; older ones are deleted from the files (trimming runs lazily, ~20% past the limit, so appends stay cheap)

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

While the app is open it looks at the folder every few seconds; once closed, about every 15 minutes. If your script runs on the same device (e.g. in [Termux](https://termux.dev/)), it can tell the app to look right away by sending a broadcast after each append:

```bash
am broadcast -a com.yighy.jsonlchat.POKE -p com.yighy.jsonlchat
```

The broadcast wakes the app even when it is closed. It carries nothing and only makes the app read the folder again, so other apps can do no harm with it.

A script that writes on its own, without having been launched by the app, can also have "… is writing" shown in the meantime:

```bash
am broadcast -a com.yighy.jsonlchat.TYPING -p com.yighy.jsonlchat --es conversation Group --es user Alice
```

`conversation` is the file name without `.jsonl`. It is only heard while the app is on screen, and goes away with the next `POKE`, when sent without `user`, or after 45 seconds.

### Letting the app run your script

A script need not stay in a loop to answer. In a conversation, open **⋮ → Script** and give:

- **Command to answer**, e.g. `cd ~/bot && python bot.py reply`. It is run a few seconds after your last message, so that a burst gets one answer. It should read the file, append its answer and stop. A reaction to your last message counts as an answer. It is also run when you react to the last message, in case that answers a question: if there is nothing to say, it should just stop.
- **Command to speak first** (optional), e.g. `cd ~/bot && python bot.py check`. It is run about every 30 minutes, day and night, and decides by itself whether to write. Tap **Allow** under *Battery* on the same screen: otherwise Android may hold it back for hours when you seldom open the app. Even so, a run can come late while the phone sleeps. The screen shows when it was last run, and what went wrong if it failed.

Termux needs two things, once: the permission asked by that screen, and `allow-external-apps=true` in `~/.termux/termux.properties`. The **Test** button tells whether both are in place. Termux needn't be open.

If the script ends without having answered (say, another copy of it held a lock), it is run again up to three times. If it fails, the chat shows the last line of its error output, with a button to try again.

Commands are stored in the app's private settings. Nothing from a conversation is ever added to them.

### Watching a conversation from a terminal

```bash
tail -f general.jsonl | jq -r '"\(.user): \(.message)"'
```

## Building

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

## Tech Stack

- Kotlin, Jetpack Compose (Material 3 Expressive), Navigation 3, adaptive layouts
- DataStore for preferences, kotlinx-serialization for the message format
- Storage Access Framework (`DocumentsContract`) for all file I/O
- WorkManager for periodic work, Termux's [`RUN_COMMAND`](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent) intent for scripts

## Limitations

- With the app closed, a message from a writer that sends no [broadcast](#instant-push-same-device-writers), such as a synced folder, may take 15 minutes or more to be noticed
- No message editing or deletion from the app (edit the JSONL file directly).
- Timestamps carry no timezone; ordering across devices in different timezones is best-effort

## License

This project is licensed under the [GNU General Public License v3.0](LICENSE).
