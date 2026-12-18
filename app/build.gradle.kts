plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "dk.roborockwidget"
    compileSdk = 34
    defaultConfig {
        applicationId = "dk.roborockwidget"
        minSdk = 26
        targetSdk = 34
<<<<<<< HEAD
        versionCode = 29
        versionName = "8.1b"
=======
        versionCode = 29
        versionName = "8.1b"
>>>>>>> parent of 00c4a75 (Skaerm blokerer ikke widget: luk-knap, kortere ventetid, billedcache)
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    signingConfigs {
        create("fixed") {
            storeFile = file("roborock.keystore")
            storePassword = "roborock123"
            keyAlias = "roborock"
            keyPassword = "roborock123"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("fixed") }
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}
dependencies {
    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")
}
