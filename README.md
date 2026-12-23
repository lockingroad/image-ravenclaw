# Image Studio (Compose Multiplatform)

Cross-platform on-device AI image studio built with **Compose Multiplatform**.

## Platform Directory Map

| Folder | Platform / Role | AI Engine & Notes |
| --- | --- | --- |
| `shared/` | **Shared Core (`:shared`)** | Shared Compose UI, theme, navigation, feature registry, and state holders |
| `shared/src/commonMain/` | Cross-platform shared code | UI screens, components, `ImageStudioFeatureRegistry`, `CutoutStudioStateHolder`, `TextEditorStateHolder` |
| `shared/src/androidMain/` | **Android** implementation | `AndroidBiRefNetOnnxEngine`, `AndroidTextAiEngine`, `AndroidModelRepository`, `AndroidPlatformBridge` |
| `shared/src/iosMain/` | **iOS** implementation | `MainViewController`, `IosVisionSegmentationEngine`, `IosVisionTextAiEngine`, `IosPlatformBridge` |
| `shared/src/macosMain/` | **macOS** implementation | `MacosOnnxSegmentationEngine`, `MacosTextAiEngine`, `MacosModelRepository`, `MacosPlatformBridge` |
| `app/` | **Android App (`:app`)** | Android entry (`MainActivity`), Photo Picker, MediaStore export, bundled `.onnx` assets |
| `iosApp/` | **iOS App (Xcode)** | SwiftUI host (`iOSApp.swift`, `ContentView.swift`), native Apple `Vision.framework` (`AppleVisionHost.swift`) |
| `macosApp/` | **macOS App (`:macosApp`)** | Compose Desktop macOS entry (`Main.kt`), macOS `MenuBar`, `FileDialog`, `.dmg`/`.pkg` packaging |

## Build & Run

- **Android APK & Tests**
  - `./gradlew :app:assembleDebug :app:testDebugUnitTest`
- **macOS Desktop App (Run & Test)**
  - `./gradlew :macosApp:run`
  - `./gradlew :macosApp:test`
  - `./gradlew :macosApp:packageDmg` *(run on macOS to generate `.dmg`)*
- **iOS App**
  - Open `iosApp/iosApp.xcodeproj` in Xcode on macOS and run on iOS Simulator or iPhone.
