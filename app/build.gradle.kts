plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val ciVersionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 70).coerceAtLeast(70)
val releaseKeystorePath = System.getenv("CALCULATOR_KEYSTORE_PATH")
val releaseKeystorePassword = System.getenv("CALCULATOR_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("CALCULATOR_KEY_ALIAS")
val releaseKeyPassword = System.getenv("CALCULATOR_KEY_PASSWORD")
val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() && !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() && file(releaseKeystorePath).exists()

android {
    namespace = "com.pakilino.litecalculator"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pakilino.litecalculator"
        minSdk = 23
        targetSdk = 35
        versionCode = ciVersionCode
        versionName = "1.0.$ciVersionCode"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("calculatorRelease") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // A stable release keystore can be supplied through GitHub Actions secrets.
            // Debug signing remains a buildable fallback until that key is configured.
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("calculatorRelease") else signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

dependencies {
    testImplementation("junit:junit:4.13.2")
}
}
