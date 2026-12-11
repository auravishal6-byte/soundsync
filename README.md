# SoundSync 1.2 - source

Multi-phone synced music player. One phone (host) serves songs from its Files over its own hotspot or the
same WiFi; the other phones join and play the same song at the same time.

## Build (no Gradle, no Android Studio)
JDK 17 + Android SDK build-tools 34 + platform 34:
aapt2 compile res -> aapt2 link (with -A assets) -> javac -> d8 -> zipalign -> apksigner (see build.sh)

## Signing
The signing keystore is NOT in this archive. Builds use the `soundsync` key held privately;
a new version must use the same key to install over an installed copy.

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
