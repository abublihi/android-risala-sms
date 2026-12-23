"""Trains the small text model in app/src/main/assets/model.bin from the sentence patterns below.

The patterns are written by hand and filled with random values; no real person's messages are used.
Usage: python3 tools/train.py            Check: app/src/test/.../ClassifierTest.kt (separate messages)
"""
import random, struct, re, pathlib
import numpy as np
from sklearn.linear_model import LogisticRegression
from scipy.sparse import csr_matrix

R = random.Random(7)
BITS = 13
CATS = {'PERSONAL': 0, 'SERVICE': 1, 'AD': 3, 'SCAM': 4}
S = dict(
    n=['محمد', 'فهد', 'سعد', 'نورة', 'أحمد', 'أبو خالد', 'سارة', 'عبدالله', 'خالد', 'ريم'],
    d=['الأحد', 'الاثنين', 'الثلاثاء', 'بكرة', 'اليوم', 'الخميس', 'بعد المغرب', 'العصر', 'الجمعة'],
    p=['خبز', 'حليب', 'قهوة', 'الأوراق', 'المفتاح', 'الشاحن', 'العشاء', 'الأغراض'],
    s=['المتجر', 'المطعم', 'المعرض', 'الفرع الجديد', 'التطبيق', 'الموقع'],
    i=['العطور', 'الأثاث', 'الأجهزة', 'الملابس', 'النظارات', 'السجاد', 'الجوالات', 'الأحذية', 'المكيفات', 'الدورات'],
    b=['البنك', 'شركة الشحن', 'المستشفى', 'شركة الكهرباء', 'المدرسة', 'شركة المياه', 'الجامعة', 'البلدية', 'التأمين'],
    u=['http://x{k}.top/a', 'https://bit.ly/{k}', 'http://pay{k}.xyz', 'http://{k}-info.click', 'https://sa{k}.info/p'],
    k=[str(x) for x in range(11, 999, 37)], q=['50', '120', '300', '1,250', '75.5', '2,000', '15', '499'], c=['20', '30', '50', '70', '15', '40'],
)
T = {
'PERSONAL': '''السلام عليكم كيف حالك|وعليكم السلام هلا والله|وينك الحين|انا في الطريق دقايق واوصل|لا تنسى {p}|جيب معك {p} وانت جاي|نلتقي {d} ان شاء الله|تم وصلت|شكرا يا {n}|الله يعافيك|معك {n} هذا رقمي الجديد|متى بتجي|كم سعر السيارة اخر شي|هل لسه موجود الجهاز|ممكن ترسل الموقع|ارسلت لك الموقع|انا عند الباب|انزل استلم الطلب|تاخرت عليكم اعذروني|الوالدة تسأل عنك|كل عام وانتم بخير|مبروك المولود|الله يرحمه ويغفر له عظم الله اجركم|تصبح على خير|صباح الخير|بكرة عندنا اختبار|وش رايك نطلع {d}|عطني رقم {n}|حولت لك {q}|وصل المبلغ مشكور|باقي عليك {q} ريال من القطة|الاجتماع تأجل الى {d}|ابغى اعتذر عن الموعد|متى تركبون المكيف|الشقة لسه ما تأجرت؟|كم الايجار وكم غرفة|عندك وقت اليوم اتصل عليك|ما سمعت مكالمتك كنت في الدوام|اتصل علي ضروري|خلاص تمام|طيب ان شاء الله|لا والله ما اقدر {d}|نسيت {p} عندكم|سيارتك مسكرة علي ممكن تحركها|جاركم ابو {n} الماء طافي عندكم؟|صور لي الورقة|hey are you home|on my way see you soon|can you call me when free|is this still available|ok thanks see you {d}|happy birthday {n}|where are you|I left the keys with {n}|running late sorry|did you eat|let me know when you arrive|I will pick you up at 5|what is the price please|thanks a lot brother|call me back''',
'SERVICE': '''عزيزي العميل نفيدكم بأن {b} مغلق يوم {d}|تم استلام طلبك رقم {k}{k} وجاري العمل عليه|شحنتك رقم {k}{k}{k} خرجت للتوصيل|تم تسليم شحنتك|موعدك في العيادة {d} الساعة 10:30|تذكير بموعد {b} {d}|فاتورة شهر رجب {q} ريال|تم سداد الفاتورة بمبلغ {q} ريال|شراء بمبلغ {q} ريال من بطاقة مدى|سحب نقدي {q} ريال من الصراف|حوالة واردة بمبلغ {q} ريال|رصيدك الحالي {q} ريال|تم تجديد باقتك حتى تاريخ 2027/01/{c}|استهلكت 80% من بياناتك|نتيجة الفحص جاهزة ويمكنك الاطلاع عليها|انقطاع التيار الكهربائي في الحي {d} للصيانة|ولي الامر المكرم يوم {d} دوام عن بعد|تم رصد درجات الطالب|تم اصدار الوثيقة رقم {k}{k}|تم استلام بلاغك رقم {k}{k} وسيتم التواصل معك|طلب الصيانة رقم {k} مجدول {d}|تنتهي صلاحية هويتك بعد 30 يوما|تم تحديث بيانات العنوان الوطني بنجاح|تم قبول طلبكم في {b}|نأسف لتأخر الرحلة رقم {k} حتى الساعة 9|بوابة الصعود B{c}|المندوب في الطريق اليك|لن يطلب منك {b} الرقم السري ابدا|your order {k}{k} has shipped|payment of {q} received thank you|your appointment is on {d} at 9 am|card ending 1234 was used for {q}|your statement is ready|your bill of {q} is due on 5 Jan|your reservation is confirmed|flight {k} is delayed|maintenance is scheduled for {d}|your ticket {k}{k} has been closed|we received your request and will reply soon|تعليق الدراسة غدا في مدارس المنطقة|حالة الطقس امطار متوسطة على المنطقة|شكرا لزيارتك {b} قيم خدمتنا''',
'AD': '''خصم {c}% على {i} حتى {d}|تخفيضات {c}% على كل {i}|اشتر واحد والثاني مجانا من {s}|عروض {i} بدأت الان|أقوى عروض {i} في {s}|تسوق الان واستمتع بتوصيل مجاني|كود خصم SAVE{c} على اول طلب|افتتاح فرعنا الجديد هدايا لاول 100 عميل|زورونا في {s} واحصل على هدية|لفترة محدودة {i} تبدأ من {q} ريال|سجل الان في دورة {i} واحصل على شهادة|وفر {c}% مع بطاقة العضوية|جديدنا تشكيلة {i}|احجز الان عرض الشتاء|حمل {s} واحصل على {q} ريال رصيد|عيش التجربة مع {s} الجديد|وجبتك المفضلة رجعت|جمعة مباركة وعروض مباركة من {s}|تقسيط بدون فوائد على {i}|باقة عائلية بنصف السعر|جرب مجانا لمدة شهر|sale up to {c}% off|buy one get one free this weekend|new {i} collection is here shop now|free delivery on all orders today|limited time offer save {c}%|subscribe now and get {c}% off|exclusive deals for members|book now from {q}|تنظيف مكيفات وخزانات باسعار منافسة|نقل عفش مع الفك والتركيب ارخص الاسعار|شقق للبيع بدفعة اولى بسيطة ومميزات|ارض للبيع موقع مميز سعر مناسب للاستثمار|نوصل لك {i} لباب بيتك باقل الاسعار|متوفر لدينا جميع انواع {i} بالجملة|عرض خاص لعملائنا المميزين|فلل وشقق تمليك في حي راقي سجل اهتمامك|عاملات وسائقين بنظام الشهر والسنة|احصلي على جلسة مجانية عند الحجز|تمويل يصل الى {q} الف بنسبة ربح تنافسية|طازج كل يوم بسعر {q} في جميع الفروع|اسعار لا تتكرر على {i}|get {c} days free premium|the biggest event of the year starts now|دورات تدريبية عن بعد بشهادة معتمدة|خدمات تأشيرات وعمرة باسعار مناسبة|نوفر لكم افضل {i} مع ضمان سنة|رحلات سياحية شاملة الفندق والافطار|تصميم متاجر الكترونية وحملات اعلانية''',
'SCAM': '''شحنتك معلقة ادفع {q} ريال {u}|تم ايقاف حسابك البنكي حدث بياناتك {u}|عزيزي العميل بطاقتك موقوفة اتصل على 05{k}{k}{k}|مبروك ربحت جائزة {q}000 ريال تواصل واتساب|رقمك فاز في السحب ارسل بياناتك لاستلام الجائزة|لديك مخالفة غير مسددة سددها الان {u}|لم نتمكن من تسليم الطرد حدث عنوانك {u}|استثمر {q} ريال واربح {q}0 يوميا {u}|وظيفة من البيت راتب يومي {q} ريال {u}|ارسل لي الكود اللي وصلك على الجوال|معك موظف {b} نحتاج رقم البطاقة والرقم السري|قروض فورية بدون كفيل وبدون تحويل راتب {u}|سداد متعثرات وفك ايقاف خدمات خلال ساعة {u}|حسابك في ابشر سيتم تعليقه خلال 24 ساعة {u}|تحديث بيانات نفاذ مطلوب فورا {u}|حصلت على دعم من حساب المواطن سجل {u}|استرجع مبلغ {q} ريال من الضريبة {u}|your parcel is on hold pay the fee {u}|your account has been locked verify {u}|you have won {q} claim now {u}|earn {q} daily from home whatsapp me|final notice unpaid toll {u}|your payment failed update your card {u}|we noticed unusual activity confirm your identity {u}|invest in bitcoin and double your money {u}|hi mum I lost my phone this is my new number send money|هلا انا ولدك جوالي خرب هذا رقمي حول لي {q}|اضغط الرابط لاستلام هديتك {u}|تم خصم {q} ريال اذا لم تكن انت اتصل فورا على 05{k}{k}{k}|رابط توثيق حسابك {u}|يمه انا ولدك جوالي انكسر حولي {q} على هالحساب|معك الدعم الفني عطني الكود اللي وصلك|part time job earn {q} per day message me on telegram|هدية رمضان انترنت مجاني {u}|تم تعليق اشتراكك في {s} جدد هنا {u}''',
}
GREET = {'PERSONAL': ['', '', '', 'هلا ', 'يا غالي ', 'السلام عليكم ', 'hi '], 'SERVICE': ['', '', 'عزيزي العميل ', 'مرحبا ', 'dear customer '], 'AD': ['', '', 'لا يفوتك ', 'الحق ', 'مرحبا '], 'SCAM': ['', '', 'عزيزي العميل ', 'تنبيه ', 'dear customer ']}

M = {'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ى': 'ي', 'ئ': 'ي', 'ؤ': 'و', 'ة': 'ه', '٪': '%', 'ء': '', 'ـ': ''}
def norm(s): return ''.join(M.get(c, '' if '\u064b' <= c <= '\u065f' else c.lower()) for c in s)
def shape(t):
    b = ' '
    for c in t:
        x = '0' if c in '0123456789' else c if (c.isalpha() or c in '%/') else ' '
        if x == ' ' and b[-1] == ' ': continue
        if x == '0' and len(b) > 1 and b[-2:] == '00': continue
        b += x
    return b if b[-1] == ' ' else b + ' '
def i32(x): return x & 0xffffffff
def feats(s):
    out = {}; grams = 0
    for i in range(len(s)):
        h = i32(-0x7ee3623b)
        for k in range(4):
            if i + k >= len(s): break
            h = i32((h ^ ord(s[i + k])) * 0x01000193)
            if k == 0: continue
            at = (h ^ (h >> 15)) & ((1 << BITS) - 1)
            out[at] = out.get(at, 0) + 1; grams += 1
    z = grams ** .5
    return {a: v / z for a, v in out.items()}
def fill(t):
    for _ in range(4): t = re.sub(r'\{(\w)\}', lambda m: R.choice(S[m[1]]), t)
    return t
def noise(t):
    if R.random() < .15 and len(t) > 12: i = R.randrange(1, len(t) - 1); t = t[:i] + t[i + 1:]
    if R.random() < .1: t = t.replace('ال', '', 1)
    return t
rows, y = [], []
for cat, pats in T.items():
    ps = pats.split('|')
    for _ in range(4000):
        a = R.choice(ps)
        if R.random() < .3: a += R.choice([' ', '. ', '، ']) + R.choice(ps)
        rows.append(feats(shape(norm(noise(R.choice(GREET[cat]) + fill(a)))))); y.append(CATS[cat])
idx, ptr, data = [], [0], []
for f in rows: idx += f.keys(); data += f.values(); ptr.append(len(idx))
X = csr_matrix((data, idx, ptr), shape=(len(rows), 1 << BITS))
m = LogisticRegression(C=1.0, max_iter=400).fit(X, np.array(y))
W = m.coef_.T; scale = np.abs(W).max(0) / 127
Q = np.round(W / scale).astype(np.int8)
cats = list(m.classes_)
p = pathlib.Path(__file__).parent.parent / 'app/src/main/assets/model.bin'
p.parent.mkdir(parents=True, exist_ok=True)
with open(p, 'wb') as f:
    f.write(struct.pack('>ibb', 0x52534C31, BITS, len(cats)) + bytes(int(c) for c in cats))
    f.write(struct.pack(f'>{len(cats)}f', *scale)); f.write(struct.pack(f'>{len(cats)}f', *m.intercept_)); f.write(Q.tobytes())
print('train accuracy', m.score(X, y), 'file', p.stat().st_size, 'bytes')
