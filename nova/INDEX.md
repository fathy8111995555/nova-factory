# NOVA — فهرس المشروع

> مولَّد بـ`gradle index`. ممنوع التعديل بإيد. المصدر: module.toml في كل جزء.

| الجزء | مكانه | بيملك إيه | مين مسؤوله | سطحه العام | حالته |
|---|---|---|---|---|---|
| agent | `agent/` | حلقة الأدوات: أربع أدوات بس، عقد إنهاء صريح، ميزانية سياق بالتوكن، حارس دوران، والتحقق اللي بيرجّع الخطأ للموديل | nova-agent | ToolLoop, Tool, ToolResult, ToolParse, ContextBudget, Guard, Verify | tested-by-unit |
| core | `core/` | الحالة الواحدة وسجل التشخيص | nova-core | NovaStatus, Diagnostic, ModelChoice | ready |
| engine | `engine/` | حدود المحرك: تحميل موديل وتوليد رد، ومفيش حاجة تانية يعرفها التطبيق | nova-engine | InferenceEngine, LoadResult, TokenEvent, Generation | interface-only |
| memory | `memory/` | ذاكرة الحقائق والحضور: مخزن مشفّر، فلتر أسرار، وقواعد الحضور | nova-memory | MemoryStore, NovaMemoryStore, FactKey, PresenceRules, PresenceTracker, PresenceLine | ready |
| app | `nova-app/` | تركيب التطبيق ودورة حياته | nova-app | MainActivity, AppState | stage0 |
| ui | `ui/` | الشاشة: بترسم الحالة وبس | nova-ui | StatusScreen | ready |

عدد الأجزاء: 6
