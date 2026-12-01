import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins { kotlin("jvm"); kotlin("plugin.compose"); id("org.jetbrains.compose") }
kotlin { jvmToolchain(17) }
dependencies {
  implementation(project(":shared"))
  implementation(compose.desktop.currentOs)
  implementation(compose.material3)
  implementation(compose.materialIconsExtended)
  implementation("com.google.zxing:core:3.5.3")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
}
compose.desktop {
  application {
    mainClass = "app.jubatus.desktop.MainKt"
    nativeDistributions {
      targetFormats(TargetFormat.Deb)
      packageName = "jubatus-remote"
      packageVersion = "1.0.0"
      description = "Jubatus Remote - telefon ve bilgisayar ekosistemi"
      vendor = "Jubatus"
      includeAllModules = true
      linux {
        iconFile.set(rootProject.file("jubatus-remote-logo.png"))
        debMaintainer = "admin@jubatus.local"
        menuGroup = "Network"
        appCategory = "Network"
      }
    }
  }
}
