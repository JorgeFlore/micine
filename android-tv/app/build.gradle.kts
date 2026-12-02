plugins {
    id("com.android.application")
}

android {
    namespace = "cl.jorgeflore.micinetv"
    compileSdk = 34

    defaultConfig {
        applicationId = "cl.jorgeflore.micinetv"
        minSdk = 24
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
    }

    // Firma fija (desde el secreto TV_KEYSTORE_B64 de GitHub) para poder actualizar
    // la app encima sin desinstalarla. Si no existe, se firma con una clave de prueba.
    val ks = file("micine-tv.keystore")
    signingConfigs {
        create("fija") {
            storeFile = ks
            storePassword = System.getenv("TV_KEYSTORE_PASS") ?: "micinetv"
            keyAlias = "micinetv"
            keyPassword = System.getenv("TV_KEYSTORE_PASS") ?: "micinetv"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (ks.exists()) signingConfigs.getByName("fija") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
