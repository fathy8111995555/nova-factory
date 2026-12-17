plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(project(":core"))
    api(project(":engine"))
    // The tool call is one JSON object; this is the same parser the app already uses on Android.
    implementation("org.json:json:20240303")
    testImplementation(libs.junit)
}

tasks.test {
    useJUnit()
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
    testLogging { events("passed", "failed", "skipped") }
}
