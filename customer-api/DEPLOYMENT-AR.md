# نشر RestPro Customer API

## قبل النشر
- قاعدة PostgreSQL مستقلة ودائمة.
- دومين HTTPS للخدمة.
- متغيرات البيئة المطلوبة: `DATABASE_URL`, `CORS_ORIGINS`, `UPLOAD_DIR`, `MAX_UPLOAD_MB`.
- أنشئ `TENANT_SLUG`, `TENANT_NAME`, و`DESKTOP_API_KEY` بشكل آمن عند تجهيز أول مطعم. المفتاح 32 حرفًا على الأقل ولا يوضع داخل Git أو تطبيق العميل.
- لا تفعّل استقبال طلبات حقيقية قبل توصيل RestPro Desktop واختبار دورة المراجعة.

## Docker
من جذر المستودع:
```bash
docker build -f customer-api/Dockerfile -t restpro-customer-api ./customer-api
docker run --env-file customer-api/.env -p 8080:8080 restpro-customer-api
```

يفتح فحص الصحة على `GET /api/health`.

## التخزين
مجلد `uploads` محلي في النسخة الحالية. عند استخدام أكثر من نسخة للخادم أو منصة لا تضمن بقاء القرص، يجب استبداله بتخزين ملفات خاص ودائم (S3-compatible) قبل استقبال صور إثبات التحويلات فعليًا.

## تنبيه تشغيلي
GitHub Actions يفحص صحة Prisma ويترجم TypeScript. نجاح CI لا يعني أن الخدمة منشورة أو أن Desktop متصل. يلزم إعداد PostgreSQL والاستضافة وHTTPS والأسرار، ثم بناء موصل Desktop واختبار رحلة الطلب كاملة.
