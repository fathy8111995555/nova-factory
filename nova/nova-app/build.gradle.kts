plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val keystoreFile = file(System.getenv("NOVA_KEYSTORE") ?: "keystore.jks")

android {
    namespace = "com.nova.app"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.builder.htmlapp.nova2"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("VERSION_CODE")?.takeIf { it.isNotBlank() }?.toInt() ?: 1104103128
        versionName = "2.0.0-stage0"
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
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)
}
