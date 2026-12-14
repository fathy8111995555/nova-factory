package com.builder.htmlapp.engine

/**
 * Backs the /subagent command. The orchestrator is created lazily and only through
 * NovaSubAgents.create, so it always uses the production gate. Confirmations are denied until an
 * in-app confirmation exists, so ask-before actions (send, call, delete) do not run.
 * UI-driving sub-agents run one at a time (the phone has one screen).
 * Skills: none are attached yet (the skills loader is a separate step).
 */
object SubAgentCommand {
    private var orch: SubAgentOrchestrator? = null
    private var counter = 0

    @Synchronized
    fun handle(arg: String, runner: SubAgentRunner): String {
        val a = arg.trim()
        return when {
            a.isEmpty() -> usage()
            a == "kill" -> {
                val o = orch
                orch = null
                o?.kill()
                "تم إيقاف كل الوكلاء الفرعيين."
            }
            a == "status" -> {
                val o = orch ?: return "مفيش وكلاء فرعيين شغالين."
                "مسجل ${o.total()} | شغال ${o.count(SubState.RUNNING)} | منتظر ${o.count(SubState.QUEUED)} | خلص ${o.count(SubState.DONE)} | مرفوض ${o.count(SubState.REFUSED)} | فشل ${o.count(SubState.FAILED)}"
            }
            else -> {
                val o = orch ?: NovaSubAgents.create(
                    allowedSkills = emptySet(),
                    runner = runner,
                    confirm = { false },
                    maxConcurrent = 1,
                ).also { orch = it }
                counter++
                when (val r = o.register(SubAgentSpec("sub-$counter", emptyList(), a))) {
                    is SubAgentOrchestrator.Reg.Ok -> "تم تسجيل وكيل فرعي #${r.id}. /subagent status للمتابعة، /subagent kill للإيقاف."
                    is SubAgentOrchestrator.Reg.Rejected -> "مرفوض: ${r.reason}"
                }
            }
        }
    }

    private fun usage() = "/subagent مهمة | status | kill"

    internal fun resetForTest() {
        orch?.kill(); orch = null; counter = 0
    }

    internal fun orchestratorForTest(): SubAgentOrchestrator? = orch
}
