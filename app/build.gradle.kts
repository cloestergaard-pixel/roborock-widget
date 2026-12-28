plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
// Versionsnummer: Hoved.Under står i version.txt, datoen (ddmmåå) sættes ved bygning. Byggenummeret er kun internt (Android kræver et stigende tal).
val baseVer: String = rootProject.file("version.txt").readText().trim()
val appBuild: Int = (project.findProperty("appBuild") as String?)?.toIntOrNull() ?: 80
val appDate: String = (project.findProperty("appDate") as String?) ?: "281226"

android {
    namespace = "dk.roborockwidget"
    compileSdk = 34
    defaultConfig {
        applicationId = "dk.roborockwidget"
        minSdk = 26
        targetSdk = 34
        versionCode = appBuild
        versionName = "$baseVer-$appDate"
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
    implementation("com.android.tools.build:apksig:8.5.2")
}
