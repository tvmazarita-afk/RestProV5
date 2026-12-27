# RestPro Customer API

خدمة API مستقلة لتطبيق طلبات العملاء، مصممة لدعم عدة مطاعم مع عزل بيانات كل مطعم.

## المبدأ التشغيلي
- RestPro Desktop هو المصدر الأساسي للأقسام والأصناف والأسعار والتوافر.
- يرسل Desktop نسخة الكتالوج إلى `PUT /api/desktop/v1/catalog`.
- تطبيق العميل يقرأ المتاح فقط من `GET /api/customer/v1/menu?tenant=<slug>`.
- طلب العميل يُحفظ بحالة `pending_review` ويظهر للموظف في قائمة الطلبات المعلقة.
- لا يوجد إرسال تلقائي للمطبخ. الموظف يراجع الطلب ثم يتعامل معه من دورة الدليفري الأصلية في RestPro.
- كل كتالوج ومستخدم وطلب مربوط بمعرّف المطعم. معرفات الأصناف مركبة مع المطعم لمنع تداخل بيانات مطعمين.
- إثباتات الدفع تحفظ في مجلد خاص ولا تُعرض كرابط عام؛ تنزيلها متاح لمفتاح Desktop الخاص بالمطعم فقط.

## التشغيل المحلي
1. ثبّت Node.js 20+ وPostgreSQL.
2. انسخ `.env.example` إلى `.env` واضبط `DATABASE_URL`.
3. نفّذ:
   ```bash
   npm install
   npx prisma generate
   npx prisma db push
   ```
4. أنشئ مفتاحًا عشوائيًا طويلًا (32 حرفًا على الأقل) وضعه مؤقتًا في `DESKTOP_API_KEY`، مع `TENANT_SLUG` و`TENANT_NAME`، ثم نفّذ `npm run tenant:create`. احتفظ بالمفتاح خارج GitHub؛ لا تحفظه في التطبيق أو المستودع.
5. شغّل `npm run dev`. فحص الخدمة: `GET /api/health`.

## المسارات
### تطبيق العميل
- `GET /api/customer/v1/menu?tenant=<slug>`
- `POST /api/customer/v1/orders` (multipart/form-data: name, phone, address, paymentMethod, items كـ JSON string، clientOrderId UUID لمنع التكرار، وpaymentProof اختياري)
- `GET /api/customer/v1/orders/:id?tenant=<slug>`

### RestPro Desktop
أرسل الترويسات `x-restpro-tenant` و`x-restpro-key`:
- `PUT /api/desktop/v1/catalog`
- `GET /api/desktop/v1/orders/pending`
- `GET /api/desktop/v1/orders/:id/payment-proof` (خاص بالمطعم)
- `POST /api/desktop/v1/orders/:id/accepted`\n- `PATCH /api/desktop/v1/orders/:id/status` لتحديث الحالة إلى preparing أو out_for_delivery أو delivered أو cancelled، مع driverName وdriverPhone عند التوصيل.

## ما لم يكتمل بعد
- موصل RestPro Desktop الفعلي: يجب مراجعته مقابل نسخة 0.1.14 وتوصيل استخراج الكتالوج وقائمة الطلبات المعلقة بدورة الدليفري الحالية. لم يتم تعديل Desktop في هذا الفرع.
- حالات التجهيز والتوصيل والكابتن ومزامنتها إلى العميل من دورة RestPro الحقيقية.
- تخزين ملفات سحابي خاص (Object Storage) بدل القرص المحلي عند النشر متعدد الخوادم.
- OTP/تحقق الهاتف، حدود الطلبات ومكافحة الإساءة، سياسة خصوصية واحتفاظ بالبيانات.
- اختبارات تلقائية شاملة لعزل المطاعم ودورة الطلب والملفات، وإعداد استضافة PostgreSQL وHTTPS ونسخ احتياطي.

هذه مرحلة تأسيسية للكود على GitHub، وليست خدمة منشورة أو متصلة حاليًا ببرنامج RestPro Desktop.