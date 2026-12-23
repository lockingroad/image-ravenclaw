import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.kotlin.compose)
}

dependencies {
  implementation(project(":shared"))
  implementation(compose.desktop.currentOs)
  implementation(libs.kotlinx.coroutines.core)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
  application {
    mainClass = "com.example.macos.MainKt"

    nativeDistributions {
      targetFormats(TargetFormat.Dmg, TargetFormat.Pkg)
      packageName = "Image Studio"
      packageVersion = "1.0.0"
      description = "Offline on-device AI Background Cutout and Text Detection Studio"

      macOS {
        bundleID = "com.aistudio.imagestudio.macos"
        dockName = "Image Studio"
      }
    }
  }
}
