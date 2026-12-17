package com.nova.agent

import java.io.File

/**
 * The first four tools, and no more.
 *
 * Four is a deliberate ceiling: every extra tool is another shape the model has to get right and
 * another way to fail. Reading, writing, one line replaced, and the shape of the tree are enough for
 * the first honest agent loop; anything else waits for evidence that it is needed.
 */
class Workspace(private val root: File, private val maxBytes: Int = 24_000) {

    val readFile = object : Tool {
        override val spec = ToolSpec(
            name = "read_file",
            description = "اقرأ ملف من مساحة العمل. الوسيط: path.",
            args = listOf("path"),
            risk = Risk.SAFE,
        )

        override fun run(args: Map<String, String>): ToolResult {
            val file = Tool.resolve(root, args["path"].orEmpty())
                ?: return ToolResult(false, "المسار مش جوه مساحة العمل: ${args["path"].orEmpty()}")
            if (!file.isFile) return ToolResult(false, "مفيش ملف بالاسم ده: ${args["path"].orEmpty()}")
            val text = runCatching { file.readText() }.getOrElse { return ToolResult(false, "مش قادر أقرا الملف.") }
            val cut = if (text.length > maxBytes) text.take(maxBytes) + "\n… (الباقي مقصوص)" else text
            return ToolResult(true, cut)
        }
    }

    val writeFile = object : Tool {
        override val spec = ToolSpec(
            name = "write_file",
            description = "اكتب ملف كامل من مساحة العمل. الوسيط: path، content.",
            args = listOf("path", "content"),
            risk = Risk.NEEDS_OK,
        )

        override fun run(args: Map<String, String>): ToolResult {
            val file = Tool.resolve(root, args["path"].orEmpty())
                ?: return ToolResult(false, "المسار مش جوه مساحة العمل: ${args["path"].orEmpty()}")
            val content = args["content"] ?: return ToolResult(false, "مفيش محتوى.")
            runCatching {
                file.parentFile?.mkdirs()
                file.writeText(content)
            }.getOrElse { return ToolResult(false, "مش قادر أكتب الملف.") }
            return ToolResult(true, "اتكتب ${file.name} (${content.length} حرف).")
        }
    }

    val replaceLine = object : Tool {
        override val spec = ToolSpec(
            name = "replace_line",
            description = "استبدل سطر واحد في ملف. الوسايط: path، line (رقم السطر من 1)، content.",
            args = listOf("path", "line", "content"),
            risk = Risk.NEEDS_OK,
        )

        override fun run(args: Map<String, String>): ToolResult {
            val file = Tool.resolve(root, args["path"].orEmpty())
                ?: return ToolResult(false, "المسار مش جوه مساحة العمل: ${args["path"].orEmpty()}")
            if (!file.isFile) return ToolResult(false, "مفيش ملف بالاسم ده: ${args["path"].orEmpty()}")
            val number = args["line"]?.trim()?.toIntOrNull()
                ?: return ToolResult(false, "رقم السطر مش رقم: ${args["line"].orEmpty()}")
            val content = args["content"] ?: return ToolResult(false, "مفيش محتوى.")
            val lines = runCatching { file.readLines().toMutableList() }
                .getOrElse { return ToolResult(false, "مش قادر أقرا الملف.") }
            if (number < 1 || number > lines.size) {
                return ToolResult(false, "رقم السطر بره الملف: $number من ${lines.size}")
            }
            lines[number - 1] = content
            runCatching { file.writeText(lines.joinToString("\n") + "\n") }
                .getOrElse { return ToolResult(false, "مش قادر أكتب الملف.") }
            return ToolResult(true, "اتغيّر السطر $number في ${file.name}.")
        }
    }

    /** The four, in the order the model meets them. */
    val tools: List<Tool> get() = listOf(readFile, writeFile, replaceLine, listTree)

    val listTree = object : Tool {
        override val spec = ToolSpec(
            name = "list_tree",
            description = "اعرض شجرة الملفات في مساحة العمل. الوسيط الاختياري: path.",
            args = listOf("path"),
            risk = Risk.SAFE,
        )

        override fun run(args: Map<String, String>): ToolResult {
            val start = if (args["path"].isNullOrBlank()) root else Tool.resolve(root, args["path"].orEmpty())
                ?: return ToolResult(false, "المسار مش جوه مساحة العمل: ${args["path"].orEmpty()}")
            if (!start.exists()) return ToolResult(false, "مفيش حاجة بالاسم ده.")
            val out = StringBuilder()
            var count = 0
            start.walkTopDown().maxDepth(4).forEach { file ->
                if (count >= 400) return@forEach
                val depth = file.relativeTo(start).path.count { it == '/' }
                out.append("  ".repeat(depth)).append(file.name).append(if (file.isDirectory) "/" else "").append('\n')
                count++
            }
            return ToolResult(true, out.toString().ifEmpty { "فاضي." })
        }
    }

    /** The four, in the order the model sees them. */
    val all: List<Tool> = listOf(readFile, writeFile, replaceLine, listTree)
}
