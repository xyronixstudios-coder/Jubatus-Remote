plugins { id("com.android.application"); kotlin("android"); kotlin("plugin.compose") }
android {
  namespace = "app.jubatus.remote"; compileSdk = 35
  defaultConfig { applicationId = "app.jubatus.remote"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "1.0.0" }
  buildFeatures { compose = true }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
  packaging { resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/INDEX.LIST", "META-INF/DEPENDENCIES", "META-INF/versions/**", "META-INF/*.kotlin_module") }
  lint { abortOnError = false }
  signingConfigs {
    create("release") {
      val ks = System.getenv("JUBATUS_KEYSTORE")
      if (ks != null) {
        storeFile = file(ks)
        storePassword = System.getenv("JUBATUS_KS_PASS")
        keyAlias = System.getenv("JUBATUS_KEY_ALIAS") ?: "jubatus"
        keyPassword = System.getenv("JUBATUS_KEY_PASS") ?: System.getenv("JUBATUS_KS_PASS")
      }
    }
  }
  buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("release") } }
}
dependencies {
  implementation(project(":shared"))
  implementation(platform("androidx.compose:compose-bom:2024.10.01"))
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.ui:ui")
  implementation("androidx.compose.material:material-icons-extended")
  implementation("androidx.activity:activity-compose:1.9.3")
  implementation("androidx.core:core-ktx:1.15.0")
}
