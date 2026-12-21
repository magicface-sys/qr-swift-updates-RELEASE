import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.services)
}

// Admin API base URL (Cloudflare Worker). Resolution order:
//   1. -PadminApiBaseUrl=https://...   (Gradle project property)
//   2. adminApiBaseUrl=https://...      in admin-app/local.properties
//   3. empty (the app shows a clear "not configured" message)
// A trailing slash is stripped.
fun resolveAdminApiBaseUrl(): String {
  val localProps = Properties()
  val localFile = rootProject.file("local.properties")
  if (localFile.exists()) {
    localFile.inputStream().use { localProps.load(it) }
  }
  val raw = (project.findProperty("adminApiBaseUrl") as String?)
    ?: localProps.getProperty("adminApiBaseUrl")
    ?: ""
  return raw.trim().trimEnd('/')
}

val adminApiBaseUrl: String = resolveAdminApiBaseUrl()
val escapedAdminApiBaseUrl: String = adminApiBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")

android {
  namespace = "com.switz.admin"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.switzadmin"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "1.0.0"

    buildConfigField("String", "ADMIN_API_BASE_URL", "\"$escapedAdminApiBaseUrl\"")
  }

  // No custom release signing config on purpose: this is a private admin tool.
  // Build and install the debug variant (./gradlew assembleDebug).
  buildTypes {
    release {
      isMinifyEnabled = false
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.playintegrity)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.okhttp)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.json.org)
}
