import { PrismaClient } from "@prisma/client";
import bcrypt from "bcryptjs";

const prisma = new PrismaClient();

async function main() {
  const password = process.env.MASTER_PASSWORD || "mattia2024";
  const passwordHash = await bcrypt.hash(password, 10);

  const existing = await prisma.admin.findFirst();
  if (existing) {
    await prisma.admin.update({
      where: { id: existing.id },
      data: { name: "Mattia Amitrano", passwordHash },
    });
    console.log("Admin aggiornato: Mattia Amitrano");
  } else {
    await prisma.admin.create({
      data: { name: "Mattia Amitrano", passwordHash },
    });
    console.log("Admin creato: Mattia Amitrano");
  }
}

main()
  .catch((e) => {
    console.error(e);
    process.exit(1);
  })
  .finally(() => prisma.$disconnect());
