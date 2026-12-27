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

// Customer-facing live menu: only enabled sections and available items are returned.
router.get("/customer/v1/menu", resolveTenant, async (req: TenantRequest, res) => {
  const sections = await prisma.menuSection.findMany({
    where: { restaurantId: req.tenantId!, isAvailable: true },
    orderBy: { sortOrder: "asc" },
    include: { items: { where: { restaurantId: req.tenantId!, isAvailable: true }, orderBy: { sortOrder: "asc" } } }
  });
  res.json({ tenant: req.tenantSlug, sections: sections.map(s => ({
    id: s.id, name: s.name, items: s.items.map(i => ({
      id: i.id, name: i.name, description: i.description, imageUrl: i.imageUrl,
      price: Number(i.price), available: i.isAvailable
    }))
  })) });
});

// Desktop pushes the current catalog. IDs must be stable in RestPro.
router.put("/desktop/v1/catalog", requireDesktopKey, async (req: TenantRequest, res) => {
  const schema = z.object({
    sections: z.array(z.object({ id: z.string().min(1), name: z.string(), sortOrder: z.number().int().default(0), isAvailable: z.boolean().default(true) })),
    items: z.array(z.object({
      id: z.string().min(1), sectionId: z.string().min(1), name: z.string(),
      description: z.string().optional(), imageUrl: z.string().url().optional(),
      price: z.number().nonnegative(), sortOrder: z.number().int().default(0), isAvailable: z.boolean().default(true)
    }))
  });
  const parsed = schema.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "invalid_catalog", details: parsed.error.flatten() });
  const { sections, items } = parsed.data;
  await prisma.$transaction(async tx => {
    for (const s of sections) await tx.menuSection.upsert({
      where: { restaurantId_id: { restaurantId: req.tenantId!, id: s.id } },
      create: { ...s, restaurantId: req.tenantId! }, update: { name: s.name, sortOrder: s.sortOrder, isAvailable: s.isAvailable }
    });
    for (const i of items) {
      await tx.menuItem.upsert({
        where: { id: i.id },
        create: { ...i, restaurantId: req.tenantId! },
        update: { sectionId: i.sectionId, name: i.name, description: i.description, imageUrl: i.imageUrl, price: i.price, sortOrder: i.sortOrder, isAvailable: i.isAvailable, restaurantId: req.tenantId! }
      });
    }
    await tx.menuSection.updateMany({ where: { restaurantId: req.tenantId!, id: { notIn: sections.map(s => s.id) } }, data: { isAvailable: false } });
    await tx.menuItem.updateMany({ where: { restaurantId: req.tenantId!, id: { notIn: items.map(i => i.id) } }, data: { isAvailable: false } });
  });
  res.json({ ok: true, sections: sections.length, items: items.length });
});

// Create order; status intentionally remains pending_review until staff confirms in RestPro.
router.post("/customer/v1/orders", resolveTenant, upload.single("paymentProof"), async (req: TenantRequest, res) => {
  const schema = z.object({
    name: z.string().trim().min(2).max(100), phone: z.string().trim().min(7).max(25),
    address: z.string().trim().min(5).max(500), notes: z.string().max(1000).optional(),
    paymentMethod: z.enum(["cash", "instapay", "vodafone"]),
    items: z.string()
  });
  const parsed = schema.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "invalid_order", details: parsed.error.flatten() });
  let requested: { itemId: string; quantity: number }[];
  try { requested = z.array(z.object({ itemId: z.string(), quantity: z.number().int().min(1).max(50) })).min(1).parse(JSON.parse(parsed.data.items)); }
  catch { return res.status(400).json({ error: "invalid_items" }); }
  const ids = [...new Set(requested.map(x => x.itemId))];
  const catalog = await prisma.menuItem.findMany({ where: { restaurantId: req.tenantId!, id: { in: ids }, isAvailable: true } });
  if (catalog.length !== ids.length) return res.status(409).json({ error: "item_unavailable_or_changed" });
  const byId = new Map(catalog.map(i => [i.id, i]));
  const total = requested.reduce((sum, line) => sum + Number(byId.get(line.itemId)!.price) * line.quantity, 0);
  const proofUrl = req.file ? "/uploads/" + req.file.filename : null;
  const order = await prisma.$transaction(async tx => {
    const customer = await tx.customer.upsert({
      where: { restaurantId_phone: { restaurantId: req.tenantId!, phone: parsed.data.phone } },
      create: { restaurantId: req.tenantId!, name: parsed.data.name, phone: parsed.data.phone, address: parsed.data.address },
      update: { name: parsed.data.name, address: parsed.data.address }
    });
    return tx.customerOrder.create({
      data: {
        restaurantId: req.tenantId!, customerId: customer.id, paymentMethod: parsed.data.paymentMethod,
        paymentProofUrl: proofUrl, notes: parsed.data.notes, addressSnapshot: parsed.data.address,
        total, status: "pending_review",
        items: { create: requested.map(line => {
          const item = byId.get(line.itemId)!;
          return { itemId: item.id, nameSnapshot: item.name, unitPrice: item.price, quantity: line.quantity, lineTotal: Number(item.price) * line.quantity };
        }) }
      },
      include: { items: true }
    });
  });
  res.status(201).json({ orderId: order.id, status: order.status, total: Number(order.total), message: "تم استلام طلبك وسيتم مراجعته من المطعم" });
});

// Desktop fetches orders for staff review. This endpoint does not send anything to the kitchen.
router.get("/desktop/v1/orders/pending", requireDesktopKey, async (req: TenantRequest, res) => {
  const orders = await prisma.customerOrder.findMany({
    where: { restaurantId: req.tenantId!, status: "pending_review" },
    orderBy: { createdAt: "asc" },
    include: { customer: true, items: true }
  });
  res.json({ orders });
});

router.post("/desktop/v1/orders/:id/accepted", requireDesktopKey, async (req: TenantRequest, res) => {
  const result = await prisma.customerOrder.updateMany({
    where: { id: req.params.id, restaurantId: req.tenantId!, status: "pending_review" },
    data: { status: "accepted" }
  });
  if (!result.count) return res.status(409).json({ error: "order_not_pending_or_not_found" });
  res.json({ ok: true });
});

router.get("/customer/v1/orders/:id", resolveTenant, async (req: TenantRequest, res) => {
  const order = await prisma.customerOrder.findFirst({
    where: { id: req.params.id, restaurantId: req.tenantId! },
    select: { id: true, status: true, createdAt: true, total: true, paymentMethod: true }
  });
  if (!order) return res.status(404).json({ error: "order_not_found" });
  res.json({ ...order, total: Number(order.total) });
});