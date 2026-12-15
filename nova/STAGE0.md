# المرحلة صفر — اللي اتعمل، واللي اتثبت، واللي لسه

**التاريخ:** ١٦ ديسمبر ٢٠٢٥، بعد نص الليل.

## اللي متسجّل على الفرع `compose` جوه `nova/`
- `core/` — الحالة الواحدة: `NovaStatus` (Starting / Working / Standby / Ready / Failed) و`Diagnostic`
  اللي بيرسم سطر الشاشة وسطر اللوج من نفس الكائن. الفشل نوع من الحالة مش حقل جنبها.
- `engine/` — حدود المحرك: `InferenceEngine` + `LoadResult` + `TokenEvent` + `Generation`،
  واختبارات على محرك مكتوب بالسكريبت. التنفيذ الحقيقي فوق llama.cpp لسه مش مكتوب (السبب في `engine/SPEC.md`).
- `ui/` — شاشة واحدة بترسم الحالة اللي بتوصلها ومبتحتفظش بحاجة.
- `nova-app/` — `AppState` (مصدر واحد) + `MainActivity`، والثيم.
- `INDEX.md` و`PLAN.md` بيتولّدوا من `module.toml` و`plan/plan.tsv`.
- بوابات البناء: انحراف الفهرس، انحراف الخطة، «الكود اتغيّر والخطة ما اتلمستش»، اتجاه التبعيات،
  منع أي حقل خطأ بره `NovaStatus`، واختبارات الحالة على JVM.

## اللي اتثبت فعلًا
- بوابات الفهرس والخطة و`checkDeps` عدّوا في تشغيل حقيقي على GitHub Actions.
- الكود اتجمّع: آخر تشغيل وصل لـ`:app:processReleaseResources`، يعني Kotlin وCompose عدّوا.
- **مفيش APK.** مفيش نسخة اتجربت على تليفونه، ومفيش بند متسجل «خلص».

## اللي وقف، وبسبب واضح
آخر تشغيل (رقم ٤٠) ما بدأش أصلًا. رسالة GitHub بالنص:
> The job was not started because recent account payments have failed or your spending limit needs to be increased.

ده حد الصرف على حساب GitHub، مش عيب في الكود. مفيش حل من جوه المشروع: مفيش runner بديل
ومفيش Android SDK بره Actions.

## اللي هيحصل أول ما البناء يرجع
1. دفعة واحدة بـ`build:` — آخر خطأ حقيقي كان اسم ثيم مش موجود، واتصلح بالفعل (`Theme.Material.NoActionBar`).
2. لو أخضر: رابط الـartifact + sha256، والأيقونة بقت جوه الحزمة من خطوة الـCI.
3. سطر الشاشة: «الأساس جاهز · المحرك لسه مش موصول» وتحته «ده بناء المرحلة صفر: الأساس والترتيب والفهرس وسجل التشخيص».
