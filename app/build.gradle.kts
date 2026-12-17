plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.scalari.traduction"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.scalari.traduction"
        minSdk = 29
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        ndk { abiFilters += listOf("arm64-v8a") }
        versionName = "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "1")
    }

    signingConfigs {
        create("perso") {
            storeFile = file("release.jks")
            storePassword = "traduction"
            keyAlias = "traduction"
            keyPassword = "traduction"
        }
    }

    buildTypes {
        release {
            // Code et ressources inutiles retirés automatiquement : appli plus légère.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("perso")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.all { t ->
            t.testLogging { showStandardStreams = true; events("passed", "failed") }
        }
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")
    testImplementation("junit:junit:4.13.2")
}
