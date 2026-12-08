# Android Serviteur Core — low-privilege installation candidate

Android Serviteur has two explicitly labelled APK variants built from the same Kotlin source:

| Variant | Label | Accessibility service | Other core functionality |
| --- | --- | --- | --- |
| `coreDebug` | Android Serviteur Core | **Absent from merged AndroidManifest.xml** | Session, sensors, selected documents, vault, camera/location, WebSocket, Firebase FCM wake, on-demand media projection |
| `fullDebug` | Android Serviteur | Present (owner opt-in required) | All features, including cross-app accessibility node inspection/click/fill/scroll |

The Core variant intentionally **cannot** control other apps via Accessibility. Its UI and `screen_control_status` state this limitation. This is not an app pretending to have permission or a workaround that grants unapproved privileges.

Google Play Protect's enhanced financial-fraud protection considers sideloaded apps that declare Accessibility, SMS or notification-listener privileges high-risk: https://developers.google.com/android/play-protect/warning-dev-guidance. The user's Play Protect warning named sensitive data access. Removing the unused Accessibility component for a Core test build addresses the manifest trigger, **but does not guarantee Play Protect will permit installation**; Play Protect may still scan and block an unrecognized APK on other grounds. Do not disable Play Protect to test this build.

## Reproducible build

```sh
cd android
gradle :app:testCoreDebugUnitTest :app:assembleCoreDebug
gradle :app:testFullDebugUnitTest :app:assembleFullDebug
```

GitHub Actions publishes separate `android-serviteur-core-arm64-debug` and `android-serviteur-arm64-debug` artifacts and checks the **compiled** core APK manifest using the Android SDK's `aapt`: it must contain neither `ServiteurAccessibilityService` nor `BIND_ACCESSIBILITY_SERVICE`, `READ_SMS`, `RECEIVE_SMS`, or `BIND_NOTIFICATION_LISTENER_SERVICE`. The full APK must retain the Accessibility service.

These are CI **debug-signed** artifacts intended solely for owner-controlled smoke tests, not a formally signed production release. Full and Core use the **same package name** `org.serviteur.android` and therefore cannot be installed side by side. If replacing one with another, their signatures must match; independent GitHub Actions runners may generate different debug signing keys. Never uninstall an app containing valuable local data without first accounting for its local non-backed-up records.

The Firebase client application ID remains `org.serviteur.android`; no new Google/Firebase project, Storage bucket, Cloud billing account or paid API is needed for Core.

## Suggested acceptance check

Confirm the installed app's title is **Android Serviteur Core**, that its Accessibility service is absent from Android Settings, that session permission/Disconnect still works, and that the owner can use a non-sensitive status tool. Confirm Play Protect's actual result on the phone before declaring the installer issue resolved.
