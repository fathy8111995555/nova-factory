import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);

/* كل اختبار بياخد نسخة نضيفة من الموديول بمخزن فاضي. */
function fresh() {
  for (const k of ['NovaMem']) delete globalThis[k];
  const p = new URL('./nova-mem.js', import.meta.url).pathname;
  delete require.cache[require.resolve(p)];
  const M = require(p);
  M.clear();
  return M;
}

test('التطبيع بيوحّد الهمزات والتاء المربوطة', () => {
  const M = fresh();
  assert.equal(M.norm('أحمد'), M.norm('احمد'));
  assert.equal(M.norm('قهوة'), M.norm('قهوه'));
  assert.equal(M.norm('مصطفى'), M.norm('مصطفي'));
  assert.equal(M.norm('  القهوة   السادة '), 'القهوه الساده');
});

test('حقيقة جديدة بتتخزن وبتتقري', () => {
  const M = fresh();
  const r = M.add('بحب القهوة السادة');
  assert.equal(r.ok, true);
  assert.equal(M.all().length, 1);
  assert.equal(M.all()[0].kind, 'preference');
  assert.equal(M.all()[0].source, 'user');
});

test('نفس الحقيقة بصيغة تانية ما بتتكررش', () => {
  const M = fresh();
  M.add('بحب القهوة');
  const r = M.add('بحب القهوه');
  assert.equal(r.duplicate, true);
  assert.equal(M.all().length, 1);
});

test('الأسرار والفلوس ما بيدخلوش', () => {
  const M = fresh();
  assert.equal(M.add('الباسورد 1234').reason, 'refused');
  assert.equal(M.add('كارت 4111 1111 1111 1111').reason, 'refused');
  assert.equal(M.add('ادفع الفاتورة').reason, 'refused');
  assert.equal(M.all().length, 0);
});

test('الفاضي ما بيتخزنش', () => {
  const M = fresh();
  assert.equal(M.add('   ').ok, false);
  assert.equal(M.all().length, 0);
});

test('الاستخراج بيلقط التفضيلات والاسم والشغل', () => {
  const M = fresh();
  const got = M.extract('أنا بحب القهوة السادة وشغال مهندس برمجيات');
  assert.ok(got.some((c) => c.kind === 'preference' && /القهوة/.test(c.text)));
  assert.ok(got.some((c) => c.kind === 'work'));
  assert.equal(M.extract('إزيك يا نوفا').length, 0);
});

test('الاستخراج بيرفض جملة فيها سر', () => {
  const M = fresh();
  assert.equal(M.extract('الباسورد بتاعي 12345678').length, 0);
});

test('capture بيحفظ غير مؤكد، والتكرار ما بيزيدش', () => {
  const M = fresh();
  assert.equal(M.capture('بحب القهوة السادة').length, 1);
  assert.equal(M.capture('بحب القهوة السادة').length, 0);
  assert.equal(M.all().length, 1);
  assert.equal(M.all()[0].source, 'auto');
});

test('الترشيح بيرجّع اللي له علاقة بس، مش كل حاجة', () => {
  const M = fresh();
  M.add('بحب القهوة السادة', { kind: 'preference' });
  M.add('بشتغل مهندس برمجيات', { kind: 'work' });
  M.add('بسكن في الإسكندرية', { kind: 'place' });
  const hits = M.recall('هاتلي حاجة عن القهوة');
  assert.equal(hits.length, 1);
  assert.match(hits[0], /القهوة/);
});

test('البحث المطبَّع بيلاقي بصيغة تانية', () => {
  const M = fresh();
  M.add('بحب القهوة');
  assert.equal(M.recall('قهوه').length, 1);
});

test('سؤال مالوش علاقة: مفيش بلوك خالص', () => {
  const M = fresh();
  M.add('بحب القهوة');
  assert.equal(M.promptBlock('عايز أعرف سعر الدولار'), '');
});

test('البلوك معلّم كبيانات ومحدود الطول', () => {
  const M = fresh();
  for (let i = 0; i < 40; i++) M.add('بحب القهوة رقم ' + i + ' ' + 'كلمة '.repeat(20));
  const b = M.promptBlock('قهوة', { maxChars: 300 });
  assert.match(b, /بيانات/);
  assert.ok(b.length <= 300, 'block was ' + b.length);
});

test('المكتوب بإيد فتحي بيغلب المستخرج في الترتيب', () => {
  const M = fresh();
  M.capture('بحب القهوة التركي', 1000);
  M.add('بحب القهوة السادة', { kind: 'preference', ts: 2000 });
  const hits = M.recall('قهوة', { mark: false });
  assert.match(hits[0], /السادة/);
});

test('السقف بيطلع المستخرج القديم قبل المكتوب بإيده', () => {
  const M = fresh();
  for (let i = 0; i < M.MAX_FACTS + 20; i++) M.capture('بحب حاجة رقم ' + i);
  M.add('حقيقة كتبها فتحي بنفسه');
  assert.ok(M.all().length <= M.MAX_FACTS);
  assert.ok(M.all().some((f) => /فتحي بنفسه/.test(f.text)));
});

test('نص شاشة الذاكرة القديمة بيترحّل لحقائق', () => {
  const M = fresh();
  const n = M.importProfileText('بشتغل مهندس\nبحب القهوة\n\n');
  assert.equal(n, 2);
  assert.equal(M.all().length, 2);
});

test('التصدير والاستيراد بيرجعوا نفس الحقائق', () => {
  const M = fresh();
  M.add('بحب القهوة');
  M.add('بسكن في الإسكندرية', { kind: 'place' });
  const json = M.exportJson();
  M.clear();
  assert.equal(M.all().length, 0);
  assert.equal(M.importJson(json), 2);
  assert.equal(M.all().length, 2);
});

test('استيراد ملف تعبان ما بيكسرش حاجة', () => {
  const M = fresh();
  assert.equal(M.importJson('{{{'), 0);
  assert.equal(M.importJson('{"facts":null}'), 0);
  assert.equal(M.all().length, 0);
});

test('الحذف بالمفتاح', () => {
  const M = fresh();
  const r = M.add('بحب القهوة');
  assert.equal(M.remove(r.id), true);
  assert.equal(M.all().length, 0);
  assert.equal(M.remove(999), false);
});

test('مخزن تعبان (JSON بايظ) بيرجع ذاكرة فاضية مش استثناء', () => {
  const M = fresh();
  globalThis.localStorage = { getItem: () => '{{{', setItem: () => {}, removeItem: () => {} };
  assert.deepEqual(M.all(), []);
  delete globalThis.localStorage;
});
test('أهل البيت بيتحفظوا كأشخاص', () => {
  const M = fresh();
  assert.deepEqual(M.capture('اسم بنتي مريم'), ['بنتي مريم']);
  assert.deepEqual(M.capture('مراتي اسمها هدى'), ['مراتي اسمها هدى']);
  assert.equal(M.all().length, 2);
  assert.equal(M.all()[0].kind, 'person');
});

test('أهل البيت بيظهروا في السؤال عنهم', () => {
  const M = fresh();
  M.capture('اسم بنتي مريم');
  assert.ok(M.promptBlock('بنتي فين').includes('مريم'));
});
