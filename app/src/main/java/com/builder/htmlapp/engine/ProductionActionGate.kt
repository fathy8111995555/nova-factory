package com.builder.htmlapp.engine

/**
 * The real gate for sub-agents. It delegates to the same rules the main agent uses:
 * ApprovalGate.decide (money is REFUSE, security/send/delete are ASK), RiskGate.classify,
 * and AppPolicy (bank and wallet apps are never allowed; only apps in the allow set are touched).
 * There is no permissive mode and no constructor flag that loosens it.
 */
class ProductionActionGate(
    private val allowedApps: () -> Set<String> = { AppPolicy.parse(null) },
) : ActionGate {

    private val pkgToken = Regex("^[a-z][a-z0-9_]*(\\.[a-z0-9_]+)+$")

    override fun check(action: String): GateVerdict {
        val tokens = action.lowercase().split(Regex("[\\s,;:()\"'/]+")).filter { it.isNotEmpty() }
        // 1. sensitive (bank / wallet / payment) apps: refuse
        if (tokens.any { AppPolicy.isSensitive(it) }) return GateVerdict.REFUSE
        // 2. money by the shared risk classifier: refuse
        if (RiskGate.classify(action) == Risk.MONEY) return GateVerdict.REFUSE
        // 3. any app package outside the allow set: refuse
        val allowed = allowedApps()
        if (tokens.any { pkgToken.matches(it) && !AppPolicy.isAllowed(allowed, it) }) return GateVerdict.REFUSE
        // 4. the shared approval gate. An empty user request means no target was pre-approved,
        //    so send/delete/security always ask.
        return when (ApprovalGate.decide("", Action("subagent", null, action, null))) {
            ApprovalGate.Decision.REFUSE -> GateVerdict.REFUSE
            ApprovalGate.Decision.ASK -> GateVerdict.ASK
            ApprovalGate.Decision.ALLOW -> GateVerdict.ALLOW
        }
    }
}

/** Thin delegate kept for callers. Same as SubAgentOrchestrator.create, always the production gate. */
object NovaSubAgents {
    fun create(
        allowedSkills: Set<String>,
        runner: SubAgentRunner,
        confirm: (String) -> Boolean,
        allowedApps: () -> Set<String> = { AppPolicy.parse(null) },
        probe: ResourceProbe = ResourceProbe { false },
        maxConcurrent: Int = 2,
    ): SubAgentOrchestrator =
        SubAgentOrchestrator.create(allowedSkills, runner, confirm, allowedApps, probe, maxConcurrent)
}
