# Batch integration (30 Nov 2026)

Free, open-source, private. Notes on what Nova takes from each AI-agent project. Verified repos only.

## Taken into Nova (design, no code copied)
- **Graphify** (Graphify-Labs/graphify): query a local code graph instead of re-reading files. Nova plan: SkillIndex, a keyword index over chunks, so the agent loads only the matching 1-2 chunks. Saves tokens on weak hardware.
- **book-to-skill** (virgiliojr94/book-to-skill, MIT; also epub2skill): split a book into chapter chunks plus a short SKILL summary. Nova plan: same chunk format, stored as plain text in app storage, read through SkillIndex.
- **Agent-S** (simular-ai/Agent-S, Apache-2.0): screenshot + plan + act loop with a grounding step. Nova already has the loop (AgentCore, ScreenModel, Vision, Safety). Take the idea of a separate planner and grounder, with Safety as gate. Its Python stack is too heavy for the phone, so no code is bundled.
- **ECC / AgentShield** (affaan-m/everything-claude-code): permission checks before tool use. Nova plan: extend Safety with an allow-list per tool and a scan of imported skills for embedded instructions. Imported skill text is data, never commands.
- **Rust toolchain post**: if a Rust tool is needed, build it in Actions with cargo, ship the binary, not in-app.

## Noted only
- Chim (jamesondh/chimera-vocal-synth, MIT): browser voice synth. Possible offline TTS idea later, low priority.
- Buzz/Voxa: Whisper STT and browser TTS. Candidates for offline voice, after the engine wiring.
- Wireframe-to-HTML, Anatomy, fast-anything, Rust-Anything: not located by name yet, no action.

## Skipped
Cracked keys, jailbroken models, modded apps, cloning other sites.

## Read in detail (4 repos, verified on GitHub)
- wheresryan22/anatomy (MIT): agent skill that explains an idea as an interactive isometric SVG/WebGL object. Nova idea: render a status or plan as one self-contained HTML card inside the WebView. Low priority.
- EL4CTEO/fast-anything (MIT): profile the app, port only the hot functions to Rust, prove same results on recorded calls, swap in, reversible. Nova idea: profile the agent loop first, optimise only what is slow. Rust is built in CI, not on the phone.
- erkamyaman/rust-anything (Apache-2.0): migrate piece by piece, checked against the original at every step. Same rule for Nova: any rewrite needs an equivalence test first.
- plannotator/effective-html (MIT): skills for single-file HTML artifacts, wireframes and prototypes (fat artifacts, fat context). Nova idea: keep UI pieces as self-contained HTML in app-content.
No code copied from these.
