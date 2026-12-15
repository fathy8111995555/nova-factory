# Nova sub-agent orchestrator

Nova can register up to 1000 sub-agents. Each is a lightweight profile: `name`, `skills`, `task`.

## Design
- **Registry**: up to 1000 profiles. The 1001st is rejected.
- **Bounded pool**: at most `maxConcurrent` run at once (default 2, up to 8). The rest wait in the queue.
- **Battery and RAM**: a `ResourceProbe` holds new starts while the phone is constrained.
- **Kill switch**: `kill()` clears the queue, interrupts running agents and rejects new ones.
- **Skills**: only audited skill commands (docs/SKILL-COMMANDS.md). Unknown skills are rejected.

## Permissions
A sub-agent gets exactly the permissions Nova itself has, never more. A profile has no permission or gate field, so a gate cannot be loosened.
Every action goes through the same `ActionGate`:
- Money, bank and wallet apps: hard refusal at registration, before start, and on every action.
- Sending as Fa, calls, deleting: ask. The in-app confirmation decides. Never auto-approved.
- Sensitive-app privacy rules: enforced by the shared gate.

## Wiring status
`ActionGate` is an interface. Production wiring to RiskGate, AppPolicy and the money refusal is the next step, with the real model runner. Today the runner is injected.

## Verification
Unit tests only (SubAgentOrchestratorTest). Not tested on the phone or the emulator. Real battery and RAM probes are not yet written.
