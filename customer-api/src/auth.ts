import { createHash, timingSafeEqual } from "node:crypto";
import type { Request, Response, NextFunction } from "express";
import { prisma } from "./db";

export type TenantRequest = Request & { tenantId?: string; tenantSlug?: string };

export async function requireDesktopKey(req: TenantRequest, res: Response, next: NextFunction) {
  try {
    const slug = String(req.header("x-restpro-tenant") || "");
    const key = String(req.header("x-restpro-key") || "");
    if (!slug || !key) return res.status(401).json({ error: "desktop_auth_required" });
    const tenant = await prisma.restaurant.findUnique({ where: { slug } });
    if (!tenant || !tenant.isActive) return res.status(401).json({ error: "invalid_tenant" });
    const incoming = Buffer.from(createHash("sha256").update(key).digest("hex"));
    const expected = Buffer.from(tenant.apiKeyHash);
    if (incoming.length !== expected.length || !timingSafeEqual(incoming, expected)) {
      return res.status(401).json({ error: "invalid_desktop_key" });
    }
    req.tenantId = tenant.id;
    req.tenantSlug = tenant.slug;
    next();
  } catch (error) { next(error); }
}

export async function resolveTenant(req: TenantRequest, res: Response, next: NextFunction) {
  const slug = String(req.query.tenant || req.params.tenant || "");
  if (!slug) return res.status(400).json({ error: "tenant_required" });
  const tenant = await prisma.restaurant.findUnique({ where: { slug } });
  if (!tenant || !tenant.isActive) return res.status(404).json({ error: "restaurant_not_found" });
  req.tenantId = tenant.id;
  req.tenantSlug = tenant.slug;
  next();
}