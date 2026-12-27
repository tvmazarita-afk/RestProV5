# RestPro Customer API

خدمة API مستقلة لتطبيق طلبات العملاء، تدعم عزل بيانات كل مطعم.

## دورة الطلب المعتمدة
- RestPro Desktop هو المصدر الأساسي للمنيو والأسعار والتوافر.
- العميل يرسل الطلب من تطبيق الهاتف، وتتحقق الخدمة من الأصناف المتاحة وأسعارها المسجلة لديها.
- Desktop يستعلم تلقائيًا عن الطلبات الجديدة كل 5 ثوانٍ.
- عند وصول الطلب، يحوله Desktop إلى **أوردر دليفري حقيقي داخل قائمة أوردرات الدليفري المعلقة** باستخدام نفس رقم وتسلسل الدليفري في RestPro.
- يبدأ الطلب في قائمة تجهيز المطبخ مباشرة دون موافقة يدوية من الموظف.
- يحتفظ Desktop بمعرف طلب التطبيق لمنع التكرار، ثم يؤكد استلامه للخدمة.
- بعد ذلك تُدار حركة الطلب من خلال دورة الدليفري الأصلية في RestPro.
- إثباتات الدفع خاصة ولا تُعرض كرابط عام.

## تشغيل الخدمة
1. Node.js 20+ وPostgreSQL.
2. انسخ `.env.example` إلى `.env` واضبط `DATABASE_URL`.
3. نفّذ `npm install` ثم `npx prisma generate` ثم `npx prisma db push`.
4. أنشئ مفتاحًا طويلًا في `DESKTOP_API_KEY`، وحدد `TENANT_SLUG` و`TENANT_NAME`، ثم نفّذ `npm run tenant:create`.
5. انشر الخدمة خلف HTTPS واضبط CORS لنطاق تطبيق العميل. لا تضع المفتاح في تطبيق العميل أو GitHub.

## المسارات
### تطبيق العميل
- `GET /api/customer/v1/menu?tenant=<slug>`
- `POST /api/customer/v1/orders` — multipart/form-data: name, phone, address, paymentMethod, items كـ JSON string، clientOrderId UUID، وpaymentProof اختياري.
- `GET /api/customer/v1/orders/:id?tenant=<slug>`

### RestPro Desktop
أرسل `x-restpro-tenant` و`x-restpro-key`:
- `PUT /api/desktop/v1/catalog`
- `GET /api/desktop/v1/orders/pending`
- `POST /api/desktop/v1/orders/:id/accepted` بعد نجاح الإدخال المحلي في قائمة الدليفري.
- `GET /api/desktop/v1/orders/:id/payment-proof`
- `PATCH /api/desktop/v1/orders/:id/status` لتحديث preparing أو out_for_delivery أو delivered أو cancelled.

## حالة التجهيز
تم إعداد جسر الاستقبال في مصدر Desktop 0.1.14 محليًا، لكنه يحتاج تشغيلًا فعليًا بعد نشر API وإعداد بيانات المطعم. مزامنة المنيو تلقائيًا من مخزن RestPro إلى API، ومزامنة حالة المطبخ/الطيار إلى التطبيق، واختبارات الطابعة الفعلية ما زالت خطوات لازمة قبل الاعتماد التجاري. لا تعتبر الخدمة منشورة أو جاهزة للعملاء قبل هذه الاختبارات.
