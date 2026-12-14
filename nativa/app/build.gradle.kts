import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun config(name: String): String =
    localProps.getProperty(name) ?: providers.gradleProperty(name).orNull ?: System.getenv(name) ?: ""

android {
    namespace = "com.cunicella.cunicars"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cunicella.cunicars.nativa"
        minSdk = 26
        targetSdk = 35
        val build = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "0.1.$build"
        buildConfigField("String", "TRACCAR_URL", "\"${config("TRACCAR_URL")}\"")
    }

    // Firma fija para que cada APK nueva se instale encima de la anterior.
    // Con el secret SIGNING_KEYSTORE_B64 en GitHub se usa esa; si no, la de debug que viene en el repo de CI.
    val storeFile = System.getenv("SIGNING_STORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (storeFile != null) {
            create("release") {
                this.storeFile = storeFile
                storePassword = System.getenv("SIGNING_PASSWORD")
                keyAlias = "cunicars"
                keyPassword = System.getenv("SIGNING_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.osmdroid)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
