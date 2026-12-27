# RestPro Customer API

خدمة API مستقلة لتطبيق طلبات العملاء، مصممة لدعم عدة مطاعم مع عزل بيانات كل مطعم.

## المبدأ التشغيلي
- RestPro Desktop هو المصدر الأساسي للأقسام والأصناف والأسعار والتوافر.
- يرسل Desktop نسخة الكتالوج إلى `PUT /api/desktop/v1/catalog`.
- تطبيق العميل يقرأ المتاح فقط من `GET /api/customer/v1/menu?tenant=<slug>`.
- طلب العميل يُحفظ بحالة `pending_review` ويظهر للموظف في قائمة الطلبات المعلقة.
- لا يوجد إرسال تلقائي للمطبخ. الموظف يراجع الطلب ثم يتعامل معه من دورة الدليفري الأصلية في RestPro.
- كل استعلام وكتابة محكوم بمعرّف المطعم، ومفتاح Desktop خاص به.

## التشغيل المحلي
1. ثبّت Node.js 20+ وPostgreSQL.
2. انسخ `.env.example` إلى `.env` واضبط `DATABASE_URL`.
3. نفّذ:
   ```bash
   npm install
   npx prisma generate
   npx prisma db push
   npm run dev
   ```
4. فحص الخدمة: `GET /api/health`.

## المسارات
### تطبيق العميل
- `GET /api/customer/v1/menu?tenant=<slug>`
- `POST /api/customer/v1/orders` (multipart/form-data: name, phone, address, paymentMethod, items كـ JSON string، وpaymentProof اختياري)
- `GET /api/customer/v1/orders/:id?tenant=<slug>`

### RestPro Desktop
أرسل الترويسات `x-restpro-tenant` و`x-restpro-key`:
- `PUT /api/desktop/v1/catalog`
- `GET /api/desktop/v1/orders/pending`
- `POST /api/desktop/v1/orders/:id/accepted`

## ما يلزم قبل التشغيل التجاري
- إضافة لوحة إدارة لإنشاء المطاعم وتدوير مفاتيح الربط؛ لا توجد مفاتيح افتراضية أو بيانات اعتماد مضمنة.
- إعداد PostgreSQL مُدار ونسخ احتياطي ومراقبة.
- تخزين إثباتات الدفع في object storage خاص مع روابط موقعة بدل مجلد محلي.
- إضافة OTP/تحقق الهاتف، حدود للطلبات ومكافحة الإساءة، سياسة احتفاظ بالبيانات.
- إضافة مزامنة/تحديث حالة الطلب والكابتن من دورة RestPro الفعلية.
- ربط موصل Desktop بعد مراجعة كود RestPro 0.1.14 وتأكيد طريقة استخراج الكتالوج واستقبال الطلبات.
- إضافة اختبارات تكامل واختبارات عزل المستأجرين قبل الإنتاج.

هذه نسخة تأسيسية للكود وليست خدمة منشورة أو متصلة حاليًا ببرنامج RestPro Desktop.