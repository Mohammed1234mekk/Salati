plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.services)
}

android {
  // Keeps R class package aligned with shared core data/domain/auth/theme packages.
  // The installed Android package name / applicationId is strictly "com.salati.management".
  namespace = "com.example"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.salati.management"
    minSdk = 24
    targetSdk = 37
    versionCode = 1
    versionName = "V1.0.0(Beta)"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      signingConfig = signingConfigs.getByName("debugConfig")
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

  sourceSets {
    getByName("main") {
      val sharedDir = layout.buildDirectory.dir("generated/sharedSources/main/java").get().asFile
      kotlin.directories.add(sharedDir.absolutePath)
    }
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

val syncSharedSources = tasks.register<Sync>("syncSharedSources") {
  from("../app/src/main/java") {
    exclude(
      "com/example/MainActivity.kt",
      "com/example/receiver/**",
      "com/example/service/**",
      "com/example/ui/overlay/**",
      "com/example/ui/SalatiViewModel.kt",
      "com/example/ui/screens/AdhkarScreen.kt",
      "com/example/ui/screens/ContactChatSheet.kt",
      "com/example/ui/screens/ForumScreen.kt",
      "com/example/ui/screens/PrayersScreen.kt",
      "com/example/ui/screens/QiblaScreen.kt",
      "com/example/ui/screens/SebhaScreen.kt",
      "com/example/ui/screens/SettingsScreen.kt"
    )
  }
  into(layout.buildDirectory.dir("generated/sharedSources/main/java"))
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
  dependsOn(syncSharedSources)
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.coil.compose)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.storage)
  implementation(libs.firebase.functions)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  debugImplementation(libs.androidx.compose.ui.tooling)
}
