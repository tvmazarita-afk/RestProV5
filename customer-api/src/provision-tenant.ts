import "dotenv/config";
import { createHash } from "node:crypto";
import { prisma } from "./db";

async function main() {
  const slug = process.env.TENANT_SLUG;
  const name = process.env.TENANT_NAME;
  const apiKey = process.env.DESKTOP_API_KEY;
  if (!slug || !name || !apiKey || apiKey.length < 32) {
    throw new Error("TENANT_SLUG, TENANT_NAME, and DESKTOP_API_KEY (at least 32 characters) are required.");
  }
  const apiKeyHash = createHash("sha256").update(apiKey).digest("hex");
  await prisma.restaurant.upsert({
    where: { slug },
    create: { slug, name, apiKeyHash },
    update: { name, apiKeyHash, isActive: true }
  });
  console.log("RestPro tenant provisioned:", slug);
}

main().catch(error => {
  console.error("RestPro tenant provisioning failed:", error);
  process.exitCode = 1;
}).finally(async () => {
  await prisma.$disconnect();
});
