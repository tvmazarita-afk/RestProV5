import { Router } from "express";
import multer from "multer";
import path from "node:path";
import fs from "node:fs";
import { randomUUID } from "node:crypto";
import { z } from "zod";
import { prisma } from "./db";
import { requireDesktopKey, resolveTenant, type TenantRequest } from "./auth";

export const router = Router();
const uploadDir = path.resolve(process.env.UPLOAD_DIR || "uploads");
fs.mkdirSync(uploadDir, { recursive: true });
const maxMb = Number(process.env.MAX_UPLOAD_MB || 5);
const upload = multer({
  storage: multer.diskStorage({
    destination: (_req, _file, cb) => cb(null, uploadDir),
    filename: (_req, file, cb) => cb(null, randomUUID() + path.extname(file.originalname).toLowerCase())
  }),
  limits: { fileSize: maxMb * 1024 * 1024 },
  fileFilter: (_req, file, cb) => cb(null, ["image/jpeg", "image/png", "image/webp"].includes(file.mimetype))
});

router.get("/health", (_req, res) => res.json({ ok: true, service: "restpro-customer-api" }));

router.get("/customer/v1/menu", resolveTenant, async (req: TenantRequest, res) => {
  const sections = await prisma.menuSection.findMany({
    where: { restaurantId: req.tenantId!, isAvailable: true },
    orderBy: { sortOrder: "asc" },
    include: { items: { where: { restaurantId: req.tenantId!, isAvailable: true }, orderBy: { sortOrder: "asc" } } }
  });
  const restaurantOptions = await prisma.restaurant.findUnique({ where: { id: req.tenantId! }, select: { extras: true, without: true, deliveryFees: true } });
  res.json({ extras: restaurantOptions?.extras || [], without: restaurantOptions?.without || [], deliveryFees: restaurantOptions?.deliveryFees || [], tenant: req.tenantSlug, sections: sections.map(s => ({
    id: s.id, name: s.name, items: s.items.map(i => ({
      id: i.id, name: i.name, description: i.description, imageUrl: i.imageUrl,
      price: Number(i.price), available: i.isAvailable
    }))
  })) });
});

router.put("/desktop/v1/catalog", requireDesktopKey, async (req: TenantRequest, res) => {
  const schema = z.object({
    extras: z.array(z.object({ id: z.string().min(1), name: z.string(), price: z.number().nonnegative() })).default([]),
    without: z.array(z.object({ id: z.string().min(1), name: z.string(), price: z.number().nonnegative().optional() })).default([]),
    deliveryFees: z.array(z.object({ id: z.string().min(1), name: z.string(), amount: z.number().nonnegative() })).default([]),
    sections: z.array(z.object({ id: z.string().min(1), name: z.string(), sortOrder: z.number().int().default(0), isAvailable: z.boolean().default(true) })),
    items: z.array(z.object({
      id: z.string().min(1), sectionId: z.string().min(1), name: z.string(),
      description: z.string().optional(), imageUrl: z.string().url().optional(),
      price: z.number().nonnegative(), sortOrder: z.number().int().default(0), isAvailable: z.boolean().default(true)
    }))
  });
  const parsed = schema.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "invalid_catalog", details: parsed.error.flatten() });
  const { sections, items, extras, without, deliveryFees } = parsed.data;
  const sectionIds = new Set(sections.map(s => s.id));
  if (items.some(i => !sectionIds.has(i.sectionId))) return res.status(400).json({ error: "item_section_missing" });
  await prisma.$transaction(async tx => {
    await tx.restaurant.update({ where: { id: req.tenantId! }, data: { extras, without, deliveryFees } });
    for (const s of sections) await tx.menuSection.upsert({
      where: { restaurantId_id: { restaurantId: req.tenantId!, id: s.id } },
      create: { ...s, restaurantId: req.tenantId! },
      update: { name: s.name, sortOrder: s.sortOrder, isAvailable: s.isAvailable }
    });
    for (const i of items) await tx.menuItem.upsert({
      where: { restaurantId_id: { restaurantId: req.tenantId!, id: i.id } },
      create: { ...i, restaurantId: req.tenantId! },
      update: { sectionId: i.sectionId, name: i.name, description: i.description, imageUrl: i.imageUrl, price: i.price, sortOrder: i.sortOrder, isAvailable: i.isAvailable }
    });
    await tx.menuSection.updateMany({ where: { restaurantId: req.tenantId!, id: { notIn: sections.map(s => s.id) } }, data: { isAvailable: false } });
    await tx.menuItem.updateMany({ where: { restaurantId: req.tenantId!, id: { notIn: items.map(i => i.id) } }, data: { isAvailable: false } });
  });
  res.json({ ok: true, sections: sections.length, items: items.length, extras: extras.length, without: without.length, deliveryFees: deliveryFees.length });
});

router.post("/customer/v1/orders", resolveTenant, upload.single("paymentProof"), async (req: TenantRequest, res) => {
  const schema = z.object({
    name: z.string().trim().min(2).max(100), phone: z.string().trim().min(7).max(25),
    address: z.string().trim().min(5).max(500), deliveryFeeId: z.string().optional(), notes: z.string().max(1000).optional(),
    paymentMethod: z.enum(["cash", "instapay", "vodafone"]), items: z.string(), clientOrderId: z.string().uuid()
  });
  const parsed = schema.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "invalid_order", details: parsed.error.flatten() });
  type RequestedLine = { itemId: string; quantity: number; extras?: { id: string; qty?: number }[]; without?: { id: string }[]; note?: string };
  let requested: RequestedLine[];
  try { requested = z.array(z.object({ itemId: z.string(), quantity: z.number().int().min(1).max(50), extras: z.array(z.object({ id: z.string(), qty: z.number().int().min(1).max(10).optional() })).default([]), without: z.array(z.object({ id: z.string() })).default([]), note: z.string().max(300).optional() })).min(1).parse(JSON.parse(parsed.data.items)); }
  catch { return res.status(400).json({ error: "invalid_items" }); }
  const existing = await prisma.customerOrder.findUnique({ where: { restaurantId_clientOrderId: { restaurantId: req.tenantId!, clientOrderId: parsed.data.clientOrderId } } });
  if (existing) return res.status(200).json({ orderId: existing.id, status: existing.status, total: Number(existing.total), message: "تم استلام الطلب بالفعل" });
  const ids = [...new Set(requested.map(x => x.itemId))];
  const catalog = await prisma.menuItem.findMany({ where: { restaurantId: req.tenantId!, id: { in: ids }, isAvailable: true } });
  if (catalog.length !== ids.length) return res.status(409).json({ error: "item_unavailable_or_changed" });
  const byId = new Map(catalog.map(i => [i.id, i]));
  const restaurantOptions = await prisma.restaurant.findUnique({ where: { id: req.tenantId! }, select: { extras: true, without: true, deliveryFees: true } });
  const allowedExtras = new Map((Array.isArray(restaurantOptions?.extras) ? restaurantOptions!.extras as any[] : []).map(x => [String(x.id), x]));
  const allowedWithout = new Map((Array.isArray(restaurantOptions?.without) ? restaurantOptions!.without as any[] : []).map(x => [String(x.id), x]));
  for (const line of requested) {
    for (const option of line.extras || []) if (!allowedExtras.has(option.id)) return res.status(409).json({ error: "option_unavailable_or_changed" });
    for (const option of line.without || []) if (!allowedWithout.has(option.id)) return res.status(409).json({ error: "option_unavailable_or_changed" });
  }
  const deliveryFeeRows = Array.isArray(restaurantOptions?.deliveryFees) ? restaurantOptions!.deliveryFees as any[] : [];
  let selectedDeliveryFee: any = null;
  if (deliveryFeeRows.length) {
    selectedDeliveryFee = deliveryFeeRows.find(x => String(x.id) === String(parsed.data.deliveryFeeId || ""));
    if (!selectedDeliveryFee) return res.status(409).json({ error: "delivery_fee_required_or_changed" });
  } else if (parsed.data.deliveryFeeId) return res.status(409).json({ error: "delivery_fee_required_or_changed" });
  const deliveryFee = Math.max(0, Number(selectedDeliveryFee?.amount) || 0);
  const total = requested.reduce((sum, line) => {
    const extrasTotal = (line.extras || []).reduce((n, x) => n + Number((allowedExtras.get(x.id) as any).price || 0) * (x.qty || 1), 0);
    return sum + (Number(byId.get(line.itemId)!.price) + extrasTotal) * line.quantity;
  }, 0) + deliveryFee;
  let order;
  try {
    order = await prisma.$transaction(async tx => {
      const customer = await tx.customer.upsert({
        where: { restaurantId_phone: { restaurantId: req.tenantId!, phone: parsed.data.phone } },
        create: { restaurantId: req.tenantId!, name: parsed.data.name, phone: parsed.data.phone, address: parsed.data.address },
        update: { name: parsed.data.name, address: parsed.data.address }
      });
      return tx.customerOrder.create({
        data: {
          restaurantId: req.tenantId!, customerId: customer.id, clientOrderId: parsed.data.clientOrderId, paymentMethod: parsed.data.paymentMethod,
          paymentProofKey: req.file?.filename, notes: parsed.data.notes, addressSnapshot: parsed.data.address,
          deliveryFeeId: selectedDeliveryFee?.id || null, deliveryFee, deliveryFeeName: selectedDeliveryFee?.name || null,
          total, status: "pending_review",
          items: { create: requested.map(line => {
            const item = byId.get(line.itemId)!;
            const extraSnapshots = (line.extras || []).map(x => { const option: any = allowedExtras.get(x.id); return { id: x.id, name: String(option.name), price: Number(option.price) || 0, qty: x.qty || 1 }; });
            const withoutSnapshots = (line.without || []).map(x => { const option: any = allowedWithout.get(x.id); return { id: x.id, name: String(option.name) }; });
            const extrasTotal = extraSnapshots.reduce((n, x) => n + x.price * x.qty, 0);
            return { restaurantId: req.tenantId!, itemId: item.id, nameSnapshot: item.name, unitPrice: item.price, quantity: line.quantity, lineTotal: (Number(item.price) + extrasTotal) * line.quantity, extras: extraSnapshots, without: withoutSnapshots, note: line.note || null };
          }) }
        }
      });
    });
  } catch (error: any) {
    // A mobile client may retry while its first request is still committing.
    // The unique (restaurantId, clientOrderId) key is the final idempotency guard.
    if (error?.code === "P2002") {
      const duplicate = await prisma.customerOrder.findUnique({
        where: { restaurantId_clientOrderId: { restaurantId: req.tenantId!, clientOrderId: parsed.data.clientOrderId } }
      });
      if (duplicate) return res.status(200).json({
        orderId: duplicate.id, status: duplicate.status, total: Number(duplicate.total), message: "تم استلام الطلب بالفعل"
      });
    }
    throw error;
  }
  res.status(201).json({ orderId: order.id, status: order.status, total: Number(order.total), message: "تم استلام طلبك، وسيتم إرساله تلقائيًا إلى نظام المطعم" });
});

router.get("/desktop/v1/orders/pending", requireDesktopKey, async (req: TenantRequest, res) => {
  const orders = await prisma.customerOrder.findMany({
    where: { restaurantId: req.tenantId!, status: "pending_review" },
    orderBy: { createdAt: "asc" }, include: { customer: true, items: true }
  });
  res.json({ orders });
});

// Payment proof is private: only the authenticated restaurant Desktop can retrieve it.
router.get("/desktop/v1/orders/:id/payment-proof", requireDesktopKey, async (req: TenantRequest, res) => {
  const order = await prisma.customerOrder.findFirst({ where: { id: String(req.params.id), restaurantId: req.tenantId! } });
  if (!order?.paymentProofKey) return res.status(404).json({ error: "payment_proof_not_found" });
  const filePath = path.join(uploadDir, path.basename(order.paymentProofKey));
  if (!fs.existsSync(filePath)) return res.status(404).json({ error: "payment_proof_file_missing" });
  res.type(path.extname(filePath)).sendFile(filePath);
});

router.post("/desktop/v1/orders/:id/accepted", requireDesktopKey, async (req: TenantRequest, res) => {
  const result = await prisma.customerOrder.updateMany({
    where: { id: String(req.params.id), restaurantId: req.tenantId!, status: "pending_review" },
    data: { status: "accepted" }
  });
  if (!result.count) return res.status(409).json({ error: "order_not_pending_or_not_found" });
  res.json({ ok: true });
});

router.patch("/desktop/v1/orders/:id/status", requireDesktopKey, async (req: TenantRequest, res) => {
  const schema = z.object({
    status: z.enum(["accepted", "preparing", "out_for_delivery", "delivered", "cancelled"]),
    driverName: z.string().trim().max(100).optional(),
    driverPhone: z.string().trim().max(25).optional()
  });
  const parsed = schema.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "invalid_order_status" });
  const order = await prisma.customerOrder.findFirst({ where: { id: String(req.params.id), restaurantId: req.tenantId! } });
  if (!order) return res.status(404).json({ error: "order_not_found" });
  const allowed: Record<string, string[]> = {
    pending_review: ["accepted", "cancelled"],
    accepted: ["preparing", "cancelled"],
    preparing: ["out_for_delivery", "cancelled"],
    out_for_delivery: ["delivered", "cancelled"],
    delivered: [],
    cancelled: []
  };
  if (order.status !== parsed.data.status && !(allowed[order.status] || []).includes(parsed.data.status)) {
    return res.status(409).json({ error: "invalid_status_transition", currentStatus: order.status });
  }
  const updated = await prisma.customerOrder.update({
    where: { id: order.id },
    data: { status: parsed.data.status, driverName: parsed.data.driverName, driverPhone: parsed.data.driverPhone }
  });
  res.json({ ok: true, orderId: updated.id, status: updated.status });
});

router.get("/customer/v1/orders/:id", resolveTenant, async (req: TenantRequest, res) => {
  const order = await prisma.customerOrder.findFirst({
    where: { id: String(req.params.id), restaurantId: req.tenantId! },
    select: { id: true, status: true, createdAt: true, total: true, paymentMethod: true, driverName: true, driverPhone: true }
  });
  if (!order) return res.status(404).json({ error: "order_not_found" });
  res.json({ ...order, total: Number(order.total) });
});