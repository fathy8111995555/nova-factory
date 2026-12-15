# Phone-agent projects: study notes (30 Nov 2026)

Licenses checked on GitHub. All Python or ADB host side, so none runs on the phone as is. Nova takes the ideas and writes its own Kotlin. Attribution is kept here.

| Project | License | What it does | What Nova takes |
|---|---|---|---|
| TencentQQGYLab/AppAgent | MIT | Vision model sees a screenshot with numbered UI elements, picks tap/swipe/text. Explore phase writes docs per app. | Numbered-element marks (Nova MarkLayout/Vision already do this). Per-app memory so the second run is faster. |
| X-PLUG/MobileAgent | MIT | Planner + reflection agents, self-check after each step. | Reflection step: compare screen before and after an action, retry once if unchanged. |
| droidrun/droidrun (mobilerun) | MIT | Accessibility tree as text, LLM agnostic, action set. | Use the accessibility tree first (cheap text), screenshot only as fallback. Fastest path on weak hardware. |
| MobileLLM/AutoDroid | MIT | Builds a UI-transition memory, prompts with only the relevant elements. | Prune the UI tree to relevant elements (same idea as SkillIndex). Cache app state transitions. |
| zai-org/Open-AutoGLM | Apache-2.0 | Phone agent model + action language (Launch, Tap, Type, Swipe, Back, Home, Wait, Take_over). | A small action language. Nova implements its own parser, ActionParser.kt, no code copied. |

## Speed plan for Nova (weak phone first)
1. Accessibility tree text before any screenshot.
2. Prune to clickable/relevant nodes, then SkillIndex for long app notes.
3. One action per step, verify by tree diff, retry once.
4. Router sends simple commands (open app, call, flashlight) straight to NovaCommands with no model call.
5. Safety gates every action. Take_over hands control to Fa for passwords and OTP. Money and payment tasks are refused outright.

Only emulator-tested so far, not on Fa's phone.

## More projects (scout lane 2)
- minitap-ai/mobile-use (Apache-2.0): planner, orchestrator, cortex and executor roles, each can use a different model. Nova idea: a cheap model for the executor, a stronger one only for planning.
- google-research/android_world (Apache-2.0): emulator environment with 116 tasks and reward from system state. Nova idea: score Nova phone logic by checking device state after a task, not by what the model says.
- Nova ReflectionStep.kt (Mobile-Agent reflection idea): retry once when the screen did not change, then replan.
