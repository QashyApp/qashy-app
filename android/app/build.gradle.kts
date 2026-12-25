plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

val appVersion = providers.fileContents(layout.settingsDirectory.file("../VERSION")).asText.get().trim()
val keystorePath = providers.environmentVariable("QASHY_KEYSTORE").orNull
val keystorePassword = providers.environmentVariable("QASHY_KEYSTORE_PASSWORD").orNull

android {
    namespace = "com.qashyapp.qashy"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "com.qashyapp.qashy"
        minSdk = 36
        targetSdk = 37
        versionCode = providers.environmentVariable("QASHY_VERSION_CODE").orNull?.toInt() ?: 1
        versionName = appVersion
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                keyAlias = "qashy"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Without the signing key, a debug key keeps the APK installable.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures { compose = true }

    // English only for now. Hebrew adds "iw" here.
    androidResources { localeFilters += "en" }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.datastore.preferences)
    implementation(libs.serialization.core)
}
