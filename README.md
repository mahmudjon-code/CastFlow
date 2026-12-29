# CastFlow

Android prototype for testing wireless-display prerequisites on phones without a built-in Smart View control.

## Version 0.1.0
- Wi-Fi Direct peer discovery.
- Optional peer-to-peer connection test.
- H.264 encoder availability check.
- Android MediaProjection permission and local frame-capture probe.
- No accounts, ads, analytics, or TV-side installation.

**Limitation:** this version does not implement the Miracast / Wi-Fi Display source protocol and does not stream video to a TV. Wi-Fi Direct and MediaProjection are separate prerequisites, not proof of Miracast support. A compatible source implementation and real TV interoperability testing are still required.

## Build
GitHub Actions builds a debug APK with JDK 17 and Gradle 8.9.

## Device test
1. Install the debug APK on the target phone.
2. Enable Wi-Fi and tap “Найти телевизор”.
3. Check whether the TV appears in the Wi-Fi Direct peer list.
4. Optionally test P2P connection.
5. Tap “Проверить захват экрана” and approve Android's system prompt.
6. Confirm the notification reports that a frame was captured.

A TV not appearing in Wi-Fi Direct discovery does not prove it cannot receive Miracast; some receivers advertise through other system mechanisms.
