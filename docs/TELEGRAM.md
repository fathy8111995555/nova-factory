# Telegram كواجهة تحكّم في Nova

## المصدر اللي اتحلّل
- [ebertti/awesome-telegram](https://github.com/ebertti/awesome-telegram) — 6.3k نجمة، آخر تحديث 2026-11-29، قائمة مختارة (بوتات، مكتبات، أدوات، قنوات). مفيش ملف رخصة في المستودع، فهي قائمة روابط مش كود.
- اللي اتأكد منه في القائمة: قسم **Bot Libs** (Python / JS / Java / Kotlin ...) وقسم **Tools**.

## اللي اتاخد منها فعليًا
1. **مسار رسمي بدون أي مكتبة**: التطبيق بيكلم Bot API الرسمي على `api.telegram.org` بـ HTTPS + long polling. صفر مكتبات، صفر تكلفة، صفر سيرفر. (القائمة نفسها بتورّد إن كل المكتبات wrappers على نفس الـ API.)
2. **بدائل لو احتجنا مكتبة بعدين** (كلها مفتوحة المصدر، اتأكدنا منها على GitHub):
   - [rubenlagus/TelegramBots](https://github.com/rubenlagus/TelegramBots) — Java، MIT، 5.5k نجمة، نشط.
   - [pengrad/java-telegram-bot-api](https://github.com/pengrad/java-telegram-bot-api) — Java، MIT، خفيف.
   - [seik/kotlin-telegram-bot](https://github.com/seik/kotlin-telegram-bot) — Kotlin.
   - [grammyjs/grammY](https://github.com/grammyjs/grammY) — JS/TS لو رحنا لـ Node.
   - [tdlib/telegram-bot-api](https://github.com/tdlib/telegram-bot-api) — سيرفر Bot API محلي (BSL-1.0) لو احتجنا webhook/حجم كبير.
3. **قاعدة أمان**: البوت يشتغل بـ allowlist لـ chat id واحد، والتوكن يتخزن على الجهاز بس.

## اللي اتعمل في Nova
- `app/src/main/java/com/builder/htmlapp/NovaTelegram.java` — جسر Java:
  - `start(token, chatId)` يخزّن في SharedPreferences ويبدأ long polling في thread منفصل.
  - `stop()` / `status()`.
  - `send(text)` و `reply(messageId, text)` — الوكيل يرد على Fa في نفس الشات.
  - أي رسالة من chat مش مسموح بتتجاهل تمامًا.
  - الجسر **مش بينفّذ أي حاجة بنفسه**: بيبلّغ طبقة الويب `window.__novaTg.onCommand({text, messageId, chatId, date})`، وهي اللي تقرر عبر risk gate.
- `ai-agent/index.html` — هوك `window.__novaTg` (onCommand / status / start / stop / send) + حدث `nova-tg-command` لأي كود موجود يسمع عليه.
- `MainActivity.java` — تسجيل `NovaTg` كـ JavascriptInterface جنب باقي الجسور.

## الأوامر المتاحة (NovaCommands.java)

كل أمر بيمر على allowlist + audit log (`nova-audit.jsonl` في مجلد التطبيق الخاص):

| الأمر | الوظيفة |
|---|---|
| `/ping` | اختبار سريع |
| `/status` | حالة Nova والجهاز (الموديل، إصدار أندرويد، حالة الصوت) |
| `/battery` | نسبة البطارية |
| `/time` | الوقت الحالي |
| `/apps [بحث]` | التطبيقات المثبتة |
| `/open اسم` | فتح تطبيق بالاسم (مطابقة دقيقة ثم جزئية) |
| `/web رابط` | فتح رابط جوه Nova |
| `/say نص` | ينطق النص (TTS) |
| `/note نص` | يسجّل ملاحظة في ملف على الجهاز |
| `/help` | قائمة الأوامر |

أي أمر تاني بيترفض ويرد بقائمة المتاح، ومفيش أي أمر بيصرف فلوس أو يبعت لحد تاني.

## الخطوة الجاية
- ربط أوامر الشات بالأدوات الفعلية: `/screen` (ملخص الشاشة)، `/tap x y`، `/type نص`، `/run هدف` — كلها من خلال نفس الـ risk gate والـ audit log.
- شاشة إعدادات بسيطة لإدخال التوكن و chat id، ومن غير أي سر داخل الكود.د.
