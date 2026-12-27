import "dotenv/config";
import { createHash } from "node:crypto";
import { PrismaClient } from "@prisma/client";

const slug = process.env.TENANT_SLUG;
const name = process.env.TENANT_NAME;
const apiKey = process.env.DESKTOP_API_KEY;
if (!slug || !name || !apiKey || apiKey.length < 32) {
  throw new Error("Set TENANT_SLUG, TENANT_NAME and a DESKTOP_API_KEY of at least 32 characters.");
}
const prisma = new PrismaClient();
async function main() {
  const apiKeyHash = createHash("sha256").update(apiKey).digest("hex");
  await prisma.restaurant.upsert({
    where: { slug },
    create: { slug, name, apiKeyHash },
    update: { name, apiKeyHash }
  });
  console.log("Tenant provisioned:", slug);
}
main().finally(() => prisma.$disconnect());