plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "cl.aramiskk.micine"
    compileSdk = 34

    defaultConfig {
        applicationId = "cl.aramiskk.micine"
        minSdk = 21
        targetSdk = 34
        val run = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionCode = run
        versionName = "1.0.$run"
    }

    val releaseKey = file("micine.jks")
    signingConfigs {
        create("release") {
            storeFile = file("micine.jks")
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
            // Si la llave no está en el repo, firma con la llave de depuración.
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
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
}
