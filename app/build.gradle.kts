import java.io.StringReader
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

fun parseDotEnv(raw: String?): Map<String, String> {
  if (raw.isNullOrBlank()) return emptyMap()
  return raw.lineSequence()
    .map { it.trim() }
    .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
    .associate { line ->
      val idx = line.indexOf('=')
      val key = line.substring(0, idx).trim()
      val value = line.substring(idx + 1).trim().removeSurrounding("\"").removeSurrounding("'")
      key to value
    }
}

fun parsePropertiesText(raw: String?): Map<String, String> {
  if (raw.isNullOrBlank()) return emptyMap()
  val props = Properties()
  props.load(StringReader(raw))
  return props.stringPropertyNames().associateWith { props.getProperty(it) }
}

val dotEnvValues = parseDotEnv(
  providers.fileContents(rootProject.layout.projectDirectory.file(".env")).asText.orNull
)
val localPropertiesValues = parsePropertiesText(
  providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull
)

fun resolveLocalConfig(key: String, defaultValue: String): String {
  return listOf(
    dotEnvValues[key],
    localPropertiesValues[key],
    providers.gradleProperty(key).orNull,
    providers.environmentVariable(key).orNull
  ).firstOrNull { !it.isNullOrBlank() } ?: defaultValue
}

fun asBuildConfigString(value: String): String {
  val escaped = value.replace("\\", "\\\\").replace("\"", "\\\"")
  return "\"$escaped\""
}

val localApiBaseUrl = resolveLocalConfig("KARSYS_API_BASE_URL", "http://10.0.2.2:3000")
val remoteApiBaseUrl = resolveLocalConfig("KARSYS_REMOTE_API_BASE_URL", "https://promo70api.amoreno.online")
val demoAccountPassword = resolveLocalConfig("KARSYS_DEMO_PASSWORD", "KarsysDemo2026!")

android {
  namespace = "com.example.promo70"
  compileSdk = 37
  defaultConfig {
    applicationId = "com.example.promo70"
    minSdk = 24
    targetSdk = 37
    versionCode = 2
    versionName = "1.0.2"
    buildConfigField("String", "REMOTE_API_BASE_URL", asBuildConfigString(remoteApiBaseUrl))
    buildConfigField("String", "DEMO_ACCOUNT_PASSWORD", asBuildConfigString(demoAccountPassword))
    buildConfigField("boolean", "FEATURE_PUBLIC_CATALOG", resolveLocalConfig("KARSYS_FEATURE_PUBLIC_CATALOG", "false"))
    buildConfigField("boolean", "FEATURE_QUOTES", resolveLocalConfig("KARSYS_FEATURE_QUOTES", "false"))
  }

  flavorDimensions += "environment"
  productFlavors {
    create("remote") {
      dimension = "environment"
      isDefault = true
      buildConfigField("String", "API_BASE_URL", asBuildConfigString(remoteApiBaseUrl))
      buildConfigField("String", "ENVIRONMENT_NAME", asBuildConfigString("remote"))
    }
    create("local") {
      dimension = "environment"
      applicationIdSuffix = ".local"
      versionNameSuffix = "-local"
      buildConfigField("String", "API_BASE_URL", asBuildConfigString(localApiBaseUrl))
      buildConfigField("String", "ENVIRONMENT_NAME", asBuildConfigString("local"))
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = true
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

base {
  archivesName.set("karsys-motriz-v${android.defaultConfig.versionName}")
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.core)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)

  // Persistence & Serialization (Jetpack DataStore)
  implementation(libs.androidx.datastore)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.kotlinx.serialization.json)

  // Networking (OkHttp)
  implementation(libs.okhttp)
  testImplementation(libs.okhttp.mockwebserver)
}
