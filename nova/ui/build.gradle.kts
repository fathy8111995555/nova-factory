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
    /* ChatController runs the tool loop, so the agent's types are part of this module's surface
       too: without this the whole ui module does not compile. */
    api(project(":agent"))
    /* The voice lives here: :ui is the only module that can see both the status type and the engine
       side, and the model runs in this process. */
    implementation(libs.onnxruntime.android)
    testImplementation(libs.junit)
}

/* The JVM cousin of the "dead app" test: the real controller, a fake engine, no emulator.
   A failed load must never end up rendering جاهز. */
tasks.withType<Test>().configureEach {
    testLogging { events("passed", "failed", "skipped") }
}
