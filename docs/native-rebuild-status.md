# Xaylense native Android rebuild

This project replaces the original Expo/React Native client with a Kotlin,
Jetpack Compose Android application. The source of truth for the feature
inventory is the `amanikbt2/Xaylens` Expo repository reviewed on 7 December
2026. The original repository contains no sign-in, social feed, messaging,
cloud API, or other backend client; the app is frontend-only. It does contain
an optional remote WebView lens experience hosted at `xaylens.onrender.com`.

## Existing feature inventory and port status

| Existing behavior | Native rebuild status |
| --- | --- |
| Camera-first portrait screen and front/rear camera switching | Implemented with CameraX preview and selector |
| Runtime camera and microphone permission prompt | Camera access gates preview; microphone permission is requested when starting video |
| Live face detection and face-status indicator | ML Kit detection and a basic status label implemented |
| Native real-time face overlays | Starter 2D Compose Canvas overlays implemented for 10 non-normal lens choices when the device supports simultaneous analysis; these are not yet parity-quality reproductions |
| Original 46-item curated native lens list | Not fully ported; the current UI includes 11 starter choices |
| Additional generated lens definitions and four AR park effects | Not ported |
| WebGL lens shaders and remote online lens WebView | Not ported; intentionally excluded from the initial native vertical slice |
| Distortion mesh, animated lens assets, and background replacement | Not ported |
| Lens category browser, search, favorites, favorite export | Not ported |
| Lens combo/layering mode | Not ported |
| Photo capture | Implemented through CameraX and MediaStore |
| Video capture with audio | Implemented through CameraX; pause/resume and background-video audio controls are not yet ported |
| Capture preview and editing studio | Not ported |
| Preview filters, caption editing, playback speed, and voice presets | Not ported |
| Saving to a named Xaylense gallery folder | Implemented through MediaStore for captures |
| Lens effects baked into captured photos/videos | Not implemented; current CameraX capture output is unfiltered even when preview overlays are visible |
| Settings for flash, camera defaults, mirroring, haptics, quality, grid, and lens engine | Not ported |
| Haptic feedback and recording timer | Not ported |
| Browser/web camera implementation | Out of scope for the Android-only native replacement |
| Privacy policy and online-lens disclosures | Existing web policy remains in the source repository; native privacy review is pending |
| App branding and package identity | Android label and package `com.amanikbt1.xaylens` configured |

The original repository's 46 lenses are the curated runtime set. It also
contains extra generated lens seeds and four separately defined AR scene
effects; those do not all appear in the runtime catalog. The original UI's
social-app description should not be confused with existing functionality:
the reviewed source contains no account, friends, feed, chat, or backend API
contracts to preserve.

## Native implementation baseline

- Kotlin, Jetpack Compose, Material 3, AndroidX, and Gradle Wrapper
- CameraX preview, image capture, and video recording, using device-supported
  quality selection with a fallback
- ML Kit face detection on a dedicated executor, using latest-frame
  backpressure and a 640x480 analysis target
- Face rectangles are transformed to match the preview's center-cropped,
  mirrored coordinate space; unit tests cover crop and mirror mapping
- MediaStore output under `Pictures/Xaylense` and `Movies/Xaylense`
- Native camera feature availability is left to CameraX for this baseline;
  detailed Camera2 capability discovery and documented vendor extension
  support remain to be implemented
- Debug builds use `com.amanikbt1.xaylens.native` so they can be installed
  alongside a signed production Xaylense app without removing its data.
- If a device rejects the four-use-case preview/photo/video/analysis
  combination, CameraX retries with preview/photo/video and disables face
  tracking for that camera. This fallback was observed on the connected
  V501W front camera; CameraX reported no supported surface combination.

No claim of a universal frame rate or zero latency is made: actual camera
features and performance vary by device, thermal state, and workload.

## Build and install

From the project root:

```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Android Studio is not required.
