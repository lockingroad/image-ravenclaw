plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.kmp.library)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.kotlin.compose)
}

kotlin {
  android {
    namespace = "com.example.shared"
    compileSdk = 36
    minSdk = 24
  }

  // macOS Desktop JVM multiplatform target (produces shared/src/macosMain)
  jvm("macos")

  // iOS targets (requires macOS + Xcode to link/build .framework and .ipa)
  listOf(
    iosArm64(),
    iosSimulatorArm64(),
  ).forEach { iosTarget ->
    iosTarget.binaries.framework {
      baseName = "ImageStudioShared"
      isStatic = true
    }
  }

  sourceSets {
    commonMain.dependencies {
      implementation(libs.compose.multiplatform.runtime)
      implementation(libs.compose.multiplatform.foundation)
      implementation(libs.compose.multiplatform.ui)
      implementation(libs.compose.multiplatform.material3)
      implementation(libs.compose.multiplatform.icons.extended)
      implementation(libs.kotlinx.coroutines.core)
    }

    androidMain.dependencies {
      implementation(libs.onnxruntime.android)
      implementation(libs.okhttp)
      implementation(libs.kotlinx.coroutines.android)
      implementation(libs.androidx.core.ktx)
    }

    val macosMain by getting {
      dependencies {
        implementation(libs.onnxruntime.jvm)
        implementation(libs.okhttp)
      }
    }
  }
}
