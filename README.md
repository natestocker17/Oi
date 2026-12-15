# Oi

Oi listens for nearby speech on an Android phone and alerts someone wearing isolating earphones. Start it from the Listen tab. It works with the screen locked until you stop it, Android stops the service, or the phone microphone becomes unavailable.

## First use

1. Install the signed APK on an Android 13 or newer ARM64 phone. Open **Oi → Start listening**. Grant microphone access while using the app and allow notifications. Look for **Live** and the ongoing listening notification.
2. Keep the phone’s microphones uncovered and point the phone toward the room. Try **Test alert** to check the notification, vibration and optional chime. This test deliberately leaves music controls alone.
3. In the companion app for your watch, allow notifications for Oi. **Speech alerts** can mirror to the watch. **Listening status** stays on the phone. Phone vibration is separate. Watch vibration and mirroring when the phone is unlocked depend on watch settings.
4. Play music at a comfortable low level. Ask someone to call out from an adjacent room. Open **Detection** to compare live mic level with the trigger level. Adjust one setting at a time.
5. Tap **Stop listening** in Oi or **Stop** in the ongoing notification when finished. Snoozing releases the mic for 5 or 15 minutes. You can resume early. There is no automatic start at boot.

If the system stops Oi during a long session, check the phone’s battery settings and sleeping-app list. Oi keeps a partial wake lock while monitoring, including during snooze, so long sessions use battery. A call, mic privacy switch, or another recorder may interrupt monitoring. Restart from the app once the mic is available.

## Tuning detection

| Setting | Starting value | Adjustment |
| --- | --- | --- |
| Sensitivity | 65% | Raise for distant calls, lower for false triggers |
| Minimum speech | 320 ms | Try 160–240 ms for a short shout or 480 ms for fewer short triggers |
| Minimum level | −55 dBFS | Try −60 dBFS for quieter voices. This is a digital level, unrelated to calibrated room loudness |
| Adaptive background | On | Tracks likely non-speech and aims for a 6 dB margin, capped at −20 dBFS. Turn off if a fan masks quiet calls |
| Cooldown | 20 seconds | Each conversation also needs four seconds of quiet before rearming |

Speech probability and level must both pass. Oi tolerates short gaps within a word. A continuing conversation keeps postponing media restoration while speech passes the thresholds. Voices on TV, recordings, singing and some household sounds may trigger Oi. It cannot tell who spoke or whether someone addressed you.

## Alerts and playback

**Defaults** are a silent Android speech notification and two phone vibration pulses. The other actions are opt-in. Alert settings take effect without restarting. Android notification settings, Do Not Disturb, the player, or the DAC may limit results.

- **English transcript** updates the same notification after the first phrase. The small US English model can mishear accents, shouting and distant voices. The initial alert does not wait for decoding.
- **Lower music volume** reduces Android’s media volume index by 10–100%, default 80%, rounded to available steps. The default wait is five seconds of quiet followed by a gradual return. This is not a perceived loudness percentage. A change in volume, output or route eligibility cancels pending restoration. Stopping or snoozing restores immediately if the original route and expected index still match. Force-stopping or disconnecting can leave that output quieter.
- **Pause music** uses Android [media sessions](https://developer.android.com/reference/android/media/session/MediaSessionManager#getActiveSessions(android.content.ComponentName)). It requires optional notification access for **Oi media controls**. This system grant is broad. The listener has no notification-reading callbacks. Oi looks at the active local session, playback state and track identity. Android may [restrict this grant](https://support.google.com/android/answer/12623953) for a sideloaded app. Leave it off if you prefer. Player support varies, including Spotify and USB Audio Player PRO. Exclusive USB, casting, remote playback, fixed-volume devices and players that bypass Android controls may not respond.
- **Resume automatically** is off by default. Oi requires a fresh pause confirmation within 1.5 seconds on the same track. It abandons resume on observable intervention, changed session, track, position, volume, routing, playback state or loss of access. It also checks for other playback. Android has no request ID proving who caused a pause and may not expose every button press. Keep this off when manual control is essential.
- When both media actions are enabled, a supported pause takes priority. Volume reduction is the fallback if a pause cannot be targeted. A player that accepts but ignores a pause request will not trigger another control. Both require a single eligible headphone, Bluetooth media or USB output.
- **Chime** is a short low-amplitude tone on the media stream. Its own level is capped. It follows mute, ducking and the current output, which can include the phone speaker.

Oi requests the built-in microphone and checks the actual recording route. It never requests Bluetooth SCO, a communication mode, audio focus or a codec change. Android controls actual codec and routing. The public [media routing query](https://developer.android.com/reference/android/media/AudioManager#getAudioDevicesForAttributes(android.media.AudioAttributes)) predicts a route. Checking the route and changing media volume are separate system calls. A race, vendor routing, DAC-local buttons or nonstandard player behaviour can defeat the checks.

### Hardware checks before relying on music controls

Start at low volume. Verify that the Bluetooth receiver still reports LDAC when listening starts. Try each player separately. Check a sustained conversation, manual volume adjustment during reduction, a track skip during pause, and disconnection during the delay. Check that playback remains paused and the phone speaker does not get louder after disconnection. Leave media actions off if anything behaves unexpectedly.

## Privacy

The application manifest has no internet or storage permission. Silero runs locally on 16 kHz mono PCM in 32 ms frames. Optional transcription keeps three seconds of lead-in and at most ten seconds total per phrase in memory. Vosk unpacks model files into private app storage. Oi never writes microphone audio or a transcript log. Settings persist. The last alert time is held in the app process. Android, synced devices and notification history can retain displayed text. Leave transcription off for sensitive conversations.

## Build and test

Use JDK 17, Android SDK platform 35 and build tools 34.0.0. Set ANDROID_HOME or sdk.dir in local.properties. Open the project in Android Studio or run the following from the project root. On Windows use gradlew.bat.

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest
./gradlew assembleRelease
```

The first build fetches the pinned, SHA-256 checked speech models. A clean build downloads them again. Tests fetch a checksum-checked [public Vosk speech sample](https://github.com/alphacep/vosk-api/blob/master/python/example/test.wav) for the test APK only. The installed app requires no downloads. The release task emits an unsigned APK under app/build/outputs/apk/release. Sign with your own key for distribution. Keep the same key for in-place updates.

The JVM tests exercise detection, conversation timing, manual changes, disconnections, restoration bounds and pause confirmation. The Android test runs actual inference and English transcription on a recorded sample. An emulator does not establish range in a home, Bluetooth codec retention, physical vibration, player compatibility or watch delivery.

## Components

- [Silero VAD v5.1.2](https://github.com/snakers4/silero-vad/tree/v5.1.2) and [ONNX Runtime](https://github.com/microsoft/onnxruntime) under MIT licences.
- [Vosk](https://github.com/alphacep/vosk-api), [vosk-model-small-en-us-0.15](https://alphacephei.com/vosk/models) and [JNA](https://github.com/java-native-access/jna) under Apache 2.0.
- Licence texts appear under **About Oi → Licences** and in app/src/main/assets.
