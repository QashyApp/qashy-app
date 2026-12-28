plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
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
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

    // A virtual phone for the encryption tests, at the oldest Android the app supports.
    testOptions {
        managedDevices {
            localDevices {
                create("phone") {
                    device = "Pixel 6"
                    apiLevel = 36
                    systemImageSource = "aosp-atd"
                    testedAbi = "x86_64"
                }
            }
        }
    }

    // English only for now. Hebrew adds "iw" here.
    androidResources {
        localeFilters += "en"
        // The logo library is read a block at a time, and its blocks are compressed already.
        noCompress += "bin"
    }
}

// Each version of the database layout is written here, so an upgrade can be checked against it.
room3 { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.sqlite)
    implementation(libs.sqlcipher)
    implementation(libs.argon2kt)
    testImplementation(libs.junit)
    // Android's own JSON reader is only a stub on the computer running the tests.
    testImplementation(libs.json)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.junit)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.datastore.preferences)
    implementation(libs.serialization.core)
    // The glass under the Glass style.
    implementation(libs.backdrop)
}
