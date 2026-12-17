plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.compiler) apply false
}

/* Configuration cache: the root directory is captured once, at configuration time, as a plain File.
   Reading Project state inside doLast is what the configuration cache rejects. */
val rootDirFile: File = rootDir

/* The index is generated from module.toml files. It is never typed by hand. */
val moduleFiles = providers.provider {
    rootDirFile.walkTopDown()
        .filter { it.isFile && it.name == "module.toml" && !it.path.contains("/build/") && !it.path.contains("/.git/") }
        .sortedBy { it.path }
        .toList()
}

/* The module.toml files are the input of the index. Declaring them is what keeps the drift gate
   alive: an output with no declared inputs has a constant cache key, so a cached INDEX.md could be
   restored from the build cache and the diff check would pass with nothing regenerated. */
val moduleTomls = fileTree(projectDir) {
    include("**/module.toml")
    exclude("**/build/**", "**/.git/**")
}

tasks.register("index") {
    val mods = moduleFiles
    val out = layout.projectDirectory.file("INDEX.md")
    val root = rootDirFile
    inputs.files(moduleTomls)
    outputs.file(out)
    doLast {
        val sb = StringBuilder()
        sb.appendLine("# NOVA — فهرس المشروع")
        sb.appendLine()
        sb.appendLine("> مولَّد بـ`gradle index`. ممنوع التعديل بإيد. المصدر: module.toml في كل جزء.")
        sb.appendLine()
        sb.appendLine("| الجزء | مكانه | بيملك إيه | مين مسؤوله | سطحه العام | حالته |")
        sb.appendLine("|---|---|---|---|---|---|")
        for (f in mods.get()) {
            val m = f.readLines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("[") }
                .mapNotNull { line ->
                    val parts = line.split("=", limit = 2)
                    if (parts.size != 2) null else parts[0].trim() to parts[1].trim().trim('"')
                }
                .toMap()
            val dir = f.parentFile.relativeTo(root).path
            sb.appendLine("| ${m["name"] ?: dir} | `${dir}/` | ${m["owns"] ?: "?"} | ${m["owner"] ?: "?"} | ${m["surface"] ?: "?"} | ${m["status"] ?: "?"} |")
        }
        sb.appendLine()
        sb.appendLine("عدد الأجزاء: ${mods.get().size}")
        out.asFile.writeText(sb.toString())
        println("index: wrote INDEX.md with ${mods.get().size} modules")
    }
}

/* Only these dependency edges are allowed. Anything else fails the build. */
val allowedEdges = mapOf(
    ":app" to setOf(":ui", ":core", ":agent", ":memory"),
    ":ui" to setOf(":core", ":engine", ":agent"),
    ":agent" to setOf(":core", ":engine"),
    ":engine" to setOf(":core"),
    ":core" to emptySet<String>(),
    /* The memory is a leaf on purpose: it must not know the app or the screens. What it needs from
       the phone (a Keystore key, a file path) arrives as an interface implemented outside. */
    ":memory" to emptySet<String>()
)

tasks.register("checkDeps") {
    val projectDirs: Map<String, File> = subprojects.associate { it.path to it.projectDir }
    val root = rootDirFile
    val edges = allowedEdges
    doLast {
        var bad = 0
        val tomlDirs = root.walkTopDown()
            .filter { it.isFile && it.name == "module.toml" && !it.path.contains("/build/") && !it.path.contains("/.git/") }
            .map { it.parentFile.absolutePath }
            .toSet()

        for ((mod, dir) in projectDirs) {
            if (dir.absolutePath !in tomlDirs) continue
            val allowed = edges[mod]
            if (allowed == null) {
                println("UNDECLARED MODULE: $mod has a module.toml but no allowed-edges entry in checkDeps")
                bad++
                continue
            }
            val f = dir.resolve("build.gradle.kts")
            if (!f.isFile) continue
            Regex("project\\(\"(:[A-Za-z0-9_.-]+)\"\\)").findAll(f.readText()).forEach { m ->
                val target = m.groupValues[1]
                if (target !in allowed) {
                    println("FORBIDDEN DEPENDENCY: $mod -> $target")
                    bad++
                }
            }
        }
        for (d in tomlDirs) {
            if (projectDirs.values.none { it.absolutePath == d }) {
                println("ORPHAN module.toml: $d is not a Gradle project")
                bad++
            }
        }
        if (bad > 0) throw GradleException("dependency rules broken: $bad")
        println("checkDeps: ok (${projectDirs.size} projects)")
    }
}

/* A failure may only live inside NovaStatus. Any error-shaped field elsewhere fails the build. */
tasks.register("checkNoErrorFields") {
    val root = rootDirFile
    doLast {
        val pattern = Regex("""\b(var|val)\s+(lastError|errorMessage|lastErr|err|errorText)\b""")
        var hits = 0
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && !it.path.contains("/build/") && it.name != "Status.kt" }
            .forEach { f ->
                f.readLines().forEachIndexed { i, line ->
                    if (pattern.containsMatchIn(line) && !line.trim().startsWith("//")) {
                        println("ERROR FIELD OUTSIDE Status.kt: ${f.relativeTo(root)}:${i + 1}: ${line.trim()}")
                        hits++
                    }
                }
            }
        if (hits > 0) throw GradleException("error-shaped fields outside NovaStatus: $hits")
        println("checkNoErrorFields: ok")
    }
}

/* The live work list: generated from plan/plan.tsv, and honest by rule. */
val planFile = layout.projectDirectory.file("plan/plan.tsv")

val allowedStates = setOf("لم يبدأ", "شغال", "خلص", "متعطل", "مستني فا")

tasks.register("plan") {
    val src = planFile
    val srcFile = planFile.asFile
    val out = layout.projectDirectory.file("PLAN.md")
    inputs.file(src)
    outputs.file(out)
    doLast {
        val rows = srcFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.split("\t").map { c -> c.trim() } }
        val sb = StringBuilder()
        sb.appendLine("# NOVA — قايمة الشغل")
        sb.appendLine()
        sb.appendLine("> مولّدة بـ`gradle plan` من `plan/plan.tsv`. ممنوع التعديل بإيد.")
        sb.appendLine("> «خلص» معناها اتجرّب على تليفونه ونجح. أي حاجة مستنية منه مكتوبة.")
        sb.appendLine()
        sb.appendLine("| المرحلة | البند | الحالة | الإثبات / السبب |")
        sb.appendLine("|---|---|---|---|")
        for (r in rows) {
            sb.appendLine("| ${r[0]} | ${r[2]} | ${r[1]} | ${r[3]} |")
        }
        sb.appendLine()
        val counts = rows.groupingBy { it[1] }.eachCount()
        val done = counts["خلص"] ?: 0
        val prog = counts["شغال"] ?: 0
        val wait = counts["مستني فا"] ?: 0
        val block = counts["متعطل"] ?: 0
        val todo = counts["لم يبدأ"] ?: 0
        sb.appendLine("عدد البنود: ${rows.size} — خلص: $done — شغال: $prog — مستني فا: $wait — متعطل: $block — لم يبدأ: $todo")
        out.asFile.writeText(sb.toString())
        println("plan: wrote PLAN.md with ${rows.size} items")
    }
}

tasks.register("checkPlan") {
    val srcFile = planFile.asFile
    val states = allowedStates
    dependsOn("plan")
    inputs.file(planFile)
    doLast {
        val rows = srcFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.split("\t").map { c -> c.trim() } }
        var bad = 0
        rows.forEachIndexed { i, r ->
            if (r.size != 4) { println("PLAN ROW ${i + 1}: needs 4 columns, has ${r.size}"); bad++; return@forEachIndexed }
            val state = r[1]
            val proof = r[3]
            if (state !in states) { println("PLAN ROW ${i + 1}: unknown state '$state'"); bad++ }
            if (state == "خلص" && !proof.startsWith("جهازه:")) {
                println("PLAN ROW ${i + 1}: marked done without proof on his device — proof must start with جهازه:")
                bad++
            }
            if (state == "متعطل" && proof.isBlank()) { println("PLAN ROW ${i + 1}: blocked without a reason"); bad++ }
        }
        if (bad > 0) throw GradleException("plan rules broken: $bad")
        println("checkPlan: ok (${rows.size} items)")
    }
}

/* The batch rule: a stage cannot be declared done as a batch with fewer than ten proven changes. */
tasks.register("checkBatch") {
    val srcFile = planFile.asFile
    dependsOn("plan")
    inputs.file(planFile)
    doLast {
        val rows = srcFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.split("\t").map { c -> c.trim() } }
        var bad = 0
        rows.groupBy { it[0] }.forEach { (stage, items) ->
            val done = items.count { it[1] == "خلص" }
            if (done == items.size && items.size < 10) {
                println("BATCH TOO SMALL: stage $stage is fully done with only ${items.size} items (rule: ten per batch)")
                bad++
            }
        }
        if (bad > 0) throw GradleException("batch rule broken: $bad")
        println("checkBatch: ok (${rows.map { it[0] }.distinct().size} stages)")
    }
}
