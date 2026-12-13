# SoundSync 1.3 - source

Multi-phone synced music player. One phone (host) serves songs from its Files over its own hotspot or the
same WiFi; the other phones join and play the same song at the same time.

## Build (no Gradle, no Android Studio)
JDK 17 + Android SDK build-tools 34 + platform 34:
aapt2 compile res -> aapt2 link (with -A assets) -> javac -> d8 -> zipalign -> apksigner (see build.sh)

## Signing
The signing keystore is NOT in this archive. Builds use the `soundsync` key held privately;
a new version must use the same key to install over an installed copy.

## What changed in 1.3 (button + stop fixes)
- Notification buttons now work: the playback engine no longer dies with the app screen, and every
  notification action (Pichhla / Play-Pause / Agla / Band) is handled in one place. Tapping the
  notification opens the app; a dead notification can no longer be left behind.
- Joined phone can stop the music: its own notification has a single "Band karo" (stops that phone,
  tells the host it left, clears the notification), plus an on-screen BAND KARO button, and its
  play/pause now asks the host instead of doing nothing.
- Host stop / session end: the host tells every joined phone to stop before closing, so no phone is
  left playing into an empty room. A dropped connection stops local playback instead of continuing.
- Join screen keeps scanning (it used to give up after 20 s and go dead when the automatic
  hotspot-gateway connect failed), and has a "Phir se dhoondo" retry.
- Screen repaints no longer jump back to the top, so volume / mute / sync offset stay in view.
- Host volume label follows the +/- buttons; seek no longer leaves the host 1.5 s ahead of clients;
  the sync offset set on a joined phone now shows on the host's phone list.
- build.sh: assets are packaged (`-A`), versionCode 4 / versionName 1.3.

## What changed in 1.2
Queue with auto-advance and next/prev, per-phone volume and mute, wider sync offset (+/-500 ms),
sleep timer, notification/lock-screen play-pause-next, "Pichhla room" quick connect, dark mode,
and a sync-test beep fired on every phone at the same instant.

## How the sync works
- Host: TCP control server :8765, HTTP file server :8766, UDP discovery :8767
- Client measures the clock offset with 9 NTP-style ping/pong samples (best round trip wins)
- Host says "play at host clock T" (T = now + 1500 ms); each client converts T into its own clock
  (T - offset + nudge) and starts MediaPlayer then, minus ~45 ms start-latency compensation
- Every 2 s the host broadcasts the position; a client re-seeks only on more than 300 ms drift
- Per-device nudge of +/- 20 ms trims a phone that still sounds late or early
