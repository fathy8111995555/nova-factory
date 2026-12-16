plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.nova.ui"
    compileSdk = 37
    compileSdkMinor = 2
    defaultConfig {
        minSdk = 26
    }
    buildFeatures {
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    api(project(":core"))
    /* The UI holds the conversation state, so it is the only module that can see both the engine
       and the status type. checkDeps allows :ui -> :engine. api, not implementation: ChatController
       takes an InferenceEngine, so the type is part of this module's public surface and the app has
       to be able to see it. */
    api(project(":engine"))
}
