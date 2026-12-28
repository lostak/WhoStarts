plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.pooltracker"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.lostak.whostarts"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions += "tier"
    productFlavors {
        create("free") {
            dimension = "tier"
            resValue("string", "app_name", "WhoStarts")
            buildConfigField("boolean", "SHOW_ADS", "true")
        }
        create("pro") {
            dimension = "tier"
            applicationIdSuffix = ".pro"
            resValue("string", "app_name", "WhoStarts Pro")
            buildConfigField("boolean", "SHOW_ADS", "false")
        }
    }

    val keystorePath = System.getenv("SIGNING_KEYSTORE_PATH")
    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystorePath != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    // Android 16 tells an app about Back in a new way. Menus only hear it from Compose 1.7 on (qa/phone_check.py tries it).
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    // In-app updates from Google Play (UpdateViews.kt). Play does the network work;
    // the app itself still asks for no internet permission.
    implementation("com.google.android.play:app-update:2.1.0")

    // Age range from Google Play where the law requires asking (AgeSignals.kt). Also over
    // IPC with the Play Store app: no internet permission.
    implementation("com.google.android.play:age-signals:0.0.6")

    testImplementation("junit:junit:4.13.2")
    // The real org.json for JVM tests of Storage's JSON (android.jar only has stubs).
    testImplementation("org.json:json:20240303")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
