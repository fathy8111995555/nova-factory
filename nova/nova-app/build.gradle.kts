plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

/* The workflow writes keystore.jks at the repository root, not in this module. Resolving it with
   file() here looked in nova/nova-app/, found nothing, and quietly produced an unsigned APK that
   cannot be installed - a green build with nothing to install. Resolve it from the repo root. */
val keystorePath = System.getenv("NOVA_KEYSTORE") ?: "keystore.jks"
val keystoreFile = File(keystorePath).let { if (it.isAbsolute) it else rootProject.file("../$keystorePath") }

val voiceTestAbi = providers.environmentVariable("NOVA_VOICE_TEST_ABI").orNull
require(voiceTestAbi == null || voiceTestAbi == "x86_64")

android {
    namespace = "com.nova.app"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.builder.htmlapp.nova2"
        minSdk = 26
        targetSdk = 35
        /* One build, one number. It was a constant (1104103130) and every build carried it, so the
           phone saw builds 304 and 305 as the same version and an install over the old APK had
           nothing to compare. The workflow's own run number makes it grow by one per build, and the
           report step reads it back out of the signed APK. */
        versionCode = System.getenv("VERSION_CODE")?.takeIf { it.isNotBlank() }?.toInt()
            ?: System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.let { 1_104_110_000 + it }
            ?: 1_104_103_132
        versionName = "2.1.0"
        /* One ABI: his phone is arm64-v8a, and the voice engine ships four. The other three would
           add about 45 MB of native libraries nobody runs. */
        ndk { abiFilters += listOf(voiceTestAbi ?: "arm64-v8a") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreFile.isFile) {
            create("release") {
                storeFile = keystoreFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
    }

    /* The working llama.cpp library already exists in this repository, built for arm64-v8a.
       It is referenced in place instead of copied, so there is exactly one copy of the binary and
       no chance of the two drifting. It is MIT (third_party/llama.cpp/LICENSE). */
    sourceSets["main"].jniLibs.srcDir(rootProject.file("../app/src/main/jniLibs"))

    // Android must extract the separate phonemizer executable into nativeLibraryDir.
    packaging { jniLibs { useLegacyPackaging = true } }

    lint {
        // One pass over the app and the libraries it depends on.
        checkDependencies = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(project(":core"))
    /* The action gate and the tool loop: the app shows the approval the gate asks for. */
    implementation(project(":agent"))
    /* The memory and its Sealer: the store lives in :memory, the Keystore key is implemented here
       because the key is the phone's, and :memory must not know the phone. */
    implementation(project(":memory"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)

    /* The provider keys are encrypted with a Keystore-held key, never kept in the plain file. */
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    /* Shizuku: the permission page asks the manager app for the binder, and the provider carries
       the answer back. The manager itself is the person's own install, not shipped here. */
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    /* The emulator gate: the app has to open on a real Android runtime without crashing. */
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
