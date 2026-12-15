# Skills - مصنع التطبيقات

ملفات تعليمات جاهزة لأي وكيل ذكاء اصطناعي (زي Instinct أو Claude Code) يشتغل على المستودع ده.
Every skill is a markdown file with a focused procedure. Read the one matching your task before editing.

## الفهرس

| File | When to read it |
|---|---|
| `add-feature-bridge.md` | Adding a new native feature (JS bridge) to the wrapper |
| `build-and-release.md` | Building an APK/AAB, changing app name or package, releasing |
| `app-content-conventions.md` | Editing the web app in `app-content/` (bridge API, meta tags) |

## قواعد عامة

- One change at a time. Commit, wait for a green Actions run, then the next change.
- Verify every commit: fetch the raw file and compare with what you intended.
- Never commit secrets. The keystore lives in GitHub Secrets only.
- Arabic text in files must be committed as proper UTF-8 (mojibake breaks the build).
