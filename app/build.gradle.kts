import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File
import java.time.Duration
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.kenvira.nandhiapp"
    minSdk = 24
    targetSdk = 36
    // AI Studio bumps these on publish; CI can override with VERSION_CODE / VERSION_NAME (Play needs a higher versionCode every upload).
    versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 14
    versionName = System.getenv("VERSION_NAME") ?: "14.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    val localProps = Properties()
    val localPropsFile = rootProject.file("local.properties")
    if (localPropsFile.exists()) {
      localPropsFile.inputStream().use { stream ->
        localProps.load(stream)
      }
    }
    val dotEnvProps = Properties()
    val dotEnvFile = rootProject.file(".env")
    if (dotEnvFile.exists()) {
      dotEnvFile.inputStream().use { stream -> dotEnvProps.load(stream) }
    }
    val rzpKeyId = localProps.getProperty("RAZORPAY_KEY_ID")
      ?: dotEnvProps.getProperty("RAZORPAY_KEY_ID")
      ?: System.getenv("RAZORPAY_KEY_ID")
      ?: "rzp_live_Ts2lnXmuwbsBHn"
    val fallbackUpi = localProps.getProperty("PLATFORM_UPI_ID")
      ?: dotEnvProps.getProperty("PLATFORM_UPI_ID")
      ?: System.getenv("PLATFORM_UPI_ID")
      ?: "nandhiapp@upi"

    buildConfigField("String", "RAZORPAY_KEY_ID", "\"$rzpKeyId\"")
    buildConfigField("String", "PLATFORM_UPI_ID", "\"$fallbackUpi\"")

    val mapsApiKey = dotEnvProps.getProperty("MAPS_API_KEY")
      ?: System.getenv("MAPS_API_KEY")
      ?: ""
    buildConfigField("String", "MAPS_API_KEY", "\"$mapsApiKey\"")
    manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      isShrinkResources = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug { signingConfig = signingConfigs.getByName("debugConfig") }
  }
  lint {
    checkReleaseBuilds = false
    abortOnError = false
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
    aidl = false
    shaders = false
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      isReturnDefaultValues = true
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
  ignoreList.add("RAZORPAY_KEY_ID")
  ignoreList.add("PLATFORM_UPI_ID")
  ignoreList.add("MAPS_API_KEY")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  implementation(libs.firebase.firestore)
  // implementation("com.google.firebase:firebase-analytics")

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  implementation(libs.firebase.auth)
  implementation(libs.firebase.messaging)
  implementation(libs.firebase.functions)
  implementation(libs.firebase.storage)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.razorpay.checkout)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.play.services.location)
  implementation(libs.play.services.maps)
  implementation(libs.maps.compose)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

tasks.withType<Test> {
  failFast = true
  timeout.set(Duration.ofMinutes(2))
  testLogging {
    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    showStandardStreams = true
  }
}

val verifyReleaseKeystore = tasks.register("verifyReleaseKeystore") {
  val configuredPath = providers.environmentVariable("KEYSTORE_PATH")
    .orElse(rootProject.layout.projectDirectory.file("my-upload-key.jks").asFile.absolutePath)
  val hasStorePassword = providers.environmentVariable("STORE_PASSWORD").map { it.isNotBlank() }.orElse(false)
  val hasKeyPassword = providers.environmentVariable("KEY_PASSWORD").map { it.isNotBlank() }.orElse(false)

  doLast {
    val path = configuredPath.get()
    val keystoreFile = File(path)
    if (!keystoreFile.exists()) {
      logger.warn(
        "WARNING: Release signing keystore file not found at '$path'. " +
          "Provide KEYSTORE_PATH, STORE_PASSWORD, and KEY_PASSWORD (or use AI Studio's managed Play signing flow) for :app:signReleaseBundle."
      )
    } else if (!hasStorePassword.get() || !hasKeyPassword.get()) {
      logger.warn(
        "WARNING: Release signing keystore found at '$path', but STORE_PASSWORD or KEY_PASSWORD is not set."
      )
    }
  }
}

tasks.matching { it.name == "signReleaseBundle" || it.name == "bundleRelease" }.configureEach {
  dependsOn(verifyReleaseKeystore)
}

