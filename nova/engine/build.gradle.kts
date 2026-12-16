plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(project(":core"))
    testImplementation(libs.junit)
}

tasks.test {
    useJUnit()
    // Use the runner's cores; a single fork on a 4-core runner wastes the machine.
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
    testLogging { events("passed", "failed", "skipped") }
}
