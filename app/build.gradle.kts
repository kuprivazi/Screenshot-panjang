plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "app.snapfit"
    compileSdk = 34
    defaultConfig {
        applicationId = "app.snapfit"
        minSdk = 30
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
        ndk { abiFilters += "arm64-v8a" }   // arm64 only, no arm32
    }
    signingConfigs {
        create("rel") {
            storeFile = file("../snapfit.jks")
            storePassword = "snapfit123"
            keyAlias = "snapfit"
            keyPassword = "snapfit123"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("rel")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    packaging { resources.excludes += listOf("/META-INF/**", "kotlin/**", "**.kotlin_builtins", "DebugProbesKt.bin") }
}
