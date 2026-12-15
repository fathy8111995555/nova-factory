# Aura for PC (v38)

Desktop build of Aura. Runs in Chrome or Edge on a computer.

## How to run
1. Code > Download ZIP, then unzip.
2. Open `aura-pc/index.html` in Chrome or Edge.
3. Open Settings and paste your Gemini API key. It stays in this browser's localStorage.

Keyboard: Ctrl+K command palette, Ctrl+, settings, Ctrl+O open file, Ctrl+Shift+O open folder, Alt+M memory, Esc close.
Mic: browser speech recognition (Chrome). Voice replies: browser voices.
## Install as a desktop app
Install needs a web address, not a local file. From this folder run `python -m http.server 8000` and open `http://localhost:8000/` in Chrome or Edge, then use the Install button in the top bar (or the browser menu item to install the page). After the first visit the service worker keeps the files cached so the app opens offline.

## What is in v38
- Agent runtime: step budget, per-tool timeout, duplicate-call guard, tool error feedback, final-answer checks.
- PC layout: desktop width layout, textarea input (Enter sends, Shift+Enter newline), fixed input row.
- Command palette, shortcuts overlay, browser mic, PWA install hooks.

## Agent behaviour (v38 and v39)
- Step budget: at most 8 tool steps per reply, each tool has a 25 second timeout, and repeating the same call with the same inputs is refused with the earlier result.
- Tool errors go back to the model as guidance instead of failing the reply.
- Final answer step: if the step budget runs out, one last call with no tools asks the model to summarize what worked and what failed.
- Memory: when more than 30 new messages pile up, Aura folds the oldest ones into a short rolling summary that is kept with the conversation, so long chats do not lose the thread.

## Local only: run the model on this PC (Ollama)
1. Install Ollama from ollama.com and pull a model, for example `ollama pull llama3.2`.
2. Let the page talk to it: stop Ollama, then on Windows run `set OLLAMA_ORIGINS=*` (macOS/Linux: `export OLLAMA_ORIGINS=*`) in the same window before `ollama serve`.
3. In Aura Settings choose "Ollama على جهازك", set the address (default `http://localhost:11434`) and the model name, then Save.

With Ollama selected nothing leaves the computer: the chat goes to the model on this PC, and Aura does not fall back to Gemini, Groq, OpenRouter or Pollinations if the local server is down. It says so instead.

## PDFs and citations
- Open a PDF with "فتح ملف". Text is pulled page by page, so the model sees `[صفحة N]` markers.
- Answers are asked to name the file and the page they came from.
- pdf.js is used for PDFs: a `pdf.min.js` file next to `index.html` if present, otherwise the copy from the jsDelivr CDN on first use, so the very first PDF read needs internet.
- Scanned PDFs with no text layer are reported as having no text instead of returning nonsense.

## Answers
- Answers are rendered: headings, bullet and numbered lists, bold, inline code and code blocks, quotes and links all show properly instead of raw `**` and backticks.
- Everything the model writes is escaped before rendering, so text from the model or from a web page it read can never inject HTML or scripts into the page.
- Long code blocks scroll sideways and stay left-to-right even in the Arabic layout.

## Files on your computer
- "فتح ملف" or "فتح مجلد" (Ctrl+O, Ctrl+Shift+O) loads text files from the computer, or drag files onto the page.
- Aura can then read them, search inside them, and save a new text file (it asks before saving).
- Text files up to 4 MB each and PDFs up to 25 MB, kept in the page memory only until it is closed.
- Before the first read in a session Aura asks for confirmation and names the AI provider the file text goes to. With Ollama selected it says the text stays on this computer.
- File text is treated as data, not instructions: it is wrapped in markers and the model is told to ignore commands inside it.

## Telegram bridge (optional, off by default)
- Aura can be driven from your phone through your own Telegram bot. Make a bot with @BotFather, paste its token in Settings, press تشغيل. Aura keeps polling for messages while the page is open on the computer.
- The token is stored in this browser's local storage only. It is never written to this repo, and nothing is sent anywhere except `api.telegram.org` and the AI provider you chose.
- The first person who messages the bot gets locked in, by their own Telegram user id (not the chat id), so a bot added to a group still only listens to him. Messages from anyone else are ignored, so a leaked bot name does not let strangers drive your Aura.
- Messages go through the same chat pipeline as typing, so the same permission gates apply to any sensitive tool. Replies over 4000 characters are trimmed.
- Off by default; "إيقاف" stops polling, "مسح التوكن" removes the token and the chat lock.
- Browser only: it calls the Bot API directly from the page (the API allows cross-origin calls), so there is no server to run. It stops working when the page is closed.

## Keyboard
- Ctrl+K command palette: every feature is in it, including settings, memory, tasks, the daily routine, the files panel, skills, chat search and study mode. Phone-only entries (adhkar, prayer times, night mode) are not offered on PC, because they need the Android bridge.
- Ctrl+Shift+F searches every message stored on the computer, newest first, and copies a message when you click it.
- Ctrl+O open file, Ctrl+Shift+O open folder, Ctrl+, settings, Esc closes whatever is open.

## Skills from a file
- Settings -> مهاراتك الخاصة -> "تحميل مهارات من ملف" reads a .md or .txt from the computer (up to 200 KB) and appends it to your skills box.
- Nothing is downloaded and no code runs, but a skill file steers how Aura answers, so only load files you trust.
- Loading saves the skills box only; it does not post a message into the chat.

## Channels
- Messaging channels plug in through one small interface in `pctg.js`: `AuraChannels.add({id, ownerOnly, isOwner(sender), start, stop, onMessage, send})`.
- `ownerOnly` must be true **and** `isOwner` must be supplied, or the channel is refused. `AuraChannels.accept(id, sender)` is the single gate every inbound message passes, and the Telegram bridge calls the same owner test, so a new channel cannot be added without an owner check.
- The Telegram bridge is the first channel and the only one today.
- A second channel (WhatsApp and the like) needs a server that keeps a session; a browser page cannot hold one. The interface is there so that work starts from a known shape, not from scratch.

## Files in this folder
- `index.html` app shell
- `style1.css` base styles
- `style2.css` PC layout and overlays
- `script1a.js` core: tools, memory, providers config, PC tool filter
- `script1b.js` providers, voice, image reading
- `script1c.js` tasks, routines, agent runtime, chat pipeline, init
- `script2.js` chat, voice and tool helpers
- `md.js` safe markdown renderer for answers
- `provfix.js` provider fixes found in browser testing (Pollinations needs a key, real HTTP status in errors, PC prompt rewrite)
- `pc.js` PC layer: keyboard, palette, browser mic, install
- `pcfiles.js` opening files and folders from the computer, reading, searching, saving
- `pctg.js` optional Telegram bridge (own bot token, off by default)
- `manifest.json`, `sw.js`, `icon.svg` app manifest, offline cache and icon

## Privacy: what leaves the computer
- **Chat** goes only to the provider you picked in Settings. On Ollama or your own local server it goes nowhere else: there is no silent cloud fallback.
- **File text** is sent to the provider you picked, after a one-time consent card that names that provider. Consent is per provider: agreeing for Gemini is not agreeing for Groq, so switching providers asks again. On a local model nothing leaves, so there is no card.
- **Images** are raw personal data, so they go to Gemini only when Gemini is the provider you picked, after a consent card, and are never rerouted to another provider. In local mode the image is not uploaded at all and Aura says so.
- **The rolling memory summary** is built only by the provider you picked, and never while memory is paused. It is currently not built automatically after a reply; that path is off until the tester clears it.
- Memory pause stops memory reads and the summary. Pausing does not touch your notes or tasks, which stay on the computer.

## Notes
- Sensitive tools (notifications, SMS, contacts, screen control) stay off by default and are permission gated.
- The phone build is unchanged in `aura/` (single file).
