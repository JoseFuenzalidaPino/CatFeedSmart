import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services")
}

// CARGAR CONFIGURACION MQTT DESDE LOCAL.PROPERTIES
val localProperties = Properties()

val localPropertiesFile = rootProject.file("local.properties")

if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use {
        localProperties.load(it)
    }
}

// OBTENER CREDENCIALES MQTT
val mqttBroker = localProperties.getProperty("mqtt.broker", "")
val mqttUsername = localProperties.getProperty("mqtt.username", "")
val mqttPassword = localProperties.getProperty("mqtt.password", "")

// PREPARAR VALORES PARA BUILDCONFIG
fun buildConfigString(value: String): String {
    return "\"" + value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r") + "\""
}

android {
    namespace = "com.example.catfeedsmart"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.catfeedsmart"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // CONFIGURACION MQTT SEGURA
        buildConfigField(
            "String",
            "MQTT_BROKER",
            buildConfigString(mqttBroker)
        )

        buildConfigField(
            "String",
            "MQTT_USERNAME",
            buildConfigString(mqttUsername)
        )

        buildConfigField(
            "String",
            "MQTT_PASSWORD",
            buildConfigString(mqttPassword)
        )
    }

    // HABILITAR BUILDCONFIG
    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf(
                    "androidx.**",
                    "kotlin.**",
                    "kotlinx.**"
                )
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    // Firebase Authentication
    implementation(platform("com.google.firebase:firebase-bom:34.0.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")

    // Autenticacion con Google
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Comunicacion MQTT
    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")
}
