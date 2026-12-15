plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "cl.aramiskk.juegos"
    compileSdk = 34

    defaultConfig {
        applicationId = "cl.aramiskk.juegos"
        minSdk = 21
        targetSdk = 34
        val run = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionCode = run
        versionName = "1.0.$run"
    }

    val releaseKey = file("../app/micine.jks")
    signingConfigs {
        create("release") {
            storeFile = releaseKey
            storePassword = System.getenv("CLAVE_PASS") ?: "micine2026"
            keyAlias = System.getenv("CLAVE_ALIAS") ?: "micine"
            keyPassword = System.getenv("CLAVE_PASS") ?: "micine2026"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (releaseKey.exists()) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
}
