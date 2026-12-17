package com.nova.agent

import java.io.File

/** How much damage a tool can do, decided by the tool itself and not by the prompt. */
enum class Risk {
    /** Reading and listing: nothing on the phone changes. */
    SAFE,

    /** Writing a file: allowed only after the person says yes. */
    NEEDS_OK,

    /** Deleting, sending, buying: it stops in review until the person confirms with their own hand. */
    REVIEW,

    /** No path at all: refused in code, never asked about, never run. */
    REFUSED,
}

/** What a tool declares about itself: the only thing the model is told, and the only thing it may call. */
data class ToolSpec(
    val name: String,
    val description: String,
    val args: List<String>,
    val risk: Risk,
)

/** The outcome of one tool call. Failure is a value, so the loop can hand it back to the model. */
data class ToolResult(
    val ok: Boolean,
    val output: String,
    val isError: Boolean = !ok,
)

/**
 * One thing the agent can do.
 *
 * A tool declares its own risk and validates its own arguments: a model that asks for something
 * outside the workspace gets a refusal as a value, not a crash and not a silent success.
 */
interface Tool {
    val spec: ToolSpec
    fun run(args: Map<String, String>): ToolResult

    companion object {
        /** A path that stays inside the workspace, or a refusal that says why. */
        fun resolve(root: File, path: String): File? {
            val clean = path.trim().replace('\\', '/')
            if (clean.isEmpty() || clean.startsWith("/") || clean.contains("..")) return null
            val file = File(root, clean).canonicalFile
            val base = root.canonicalFile
            return if (file.path == base.path || file.path.startsWith(base.path + File.separator)) file else null
        }
    }
}
