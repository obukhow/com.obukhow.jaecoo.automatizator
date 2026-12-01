plugins {
    id("com.android.application")
}

android {
    namespace = "com.obukhow.jaecoo.automatizator"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.obukhow.jaecoo.automatizator"
        minSdk = 28
        targetSdk = 28
        versionCode = 2
        versionName = "0.2.0"
    }

    signingConfigs {
        create("release") {
            storeFile = file(
                providers.environmentVariable("ANDROID_KEYSTORE_PATH")
                    .getOrElse("missing-release-keystore.jks"),
            )
            storePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").getOrElse("")
            keyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").getOrElse("")
            keyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").getOrElse("")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    // Sideloaded HU app (not Play Store).
    lint {
        checkReleaseBuilds = false
        disable += "ExpiredTargetSdkVersion"
    }
}

base {
    archivesName.set("JePlay-Automatizator-${android.defaultConfig.versionName}")
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    testImplementation("junit:junit:4.13.2")
}
