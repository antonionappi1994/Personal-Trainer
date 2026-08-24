/**
 * Inizializza il database Turso di produzione:
 * applica le migrazioni Prisma e crea l'utenza admin.
 *
 * Uso:
 *   TURSO_DATABASE_URL="libsql://..." TURSO_AUTH_TOKEN="..." \
 *   MASTER_PASSWORD="..." npx tsx scripts/setup-turso-db.ts
 */
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { createClient } from "@libsql/client";

async function main() {
  const url = process.env.TURSO_DATABASE_URL;
  const authToken = process.env.TURSO_AUTH_TOKEN;
  if (!url) {
    console.error("Errore: imposta TURSO_DATABASE_URL (e TURSO_AUTH_TOKEN).");
    process.exit(1);
  }

  // hrana-over-http funziona anche dietro proxy che bloccano i websocket
  const httpUrl = url.replace(/^libsql:\/\//, "https://");
  const db = createClient({ url: httpUrl, authToken });

  const migrationsDir = join(__dirname, "..", "prisma", "migrations");
  const dirs = readdirSync(migrationsDir, { withFileTypes: true })
    .filter((d) => d.isDirectory())
    .map((d) => d.name)
    .sort();

  for (const dir of dirs) {
    const sql = readFileSync(join(migrationsDir, dir, "migration.sql"), "utf8");
    const statements = sql
      .split(";")
      .map((s) => s.trim())
      .filter(Boolean);
    for (const stmt of statements) {
      try {
        await db.execute(stmt);
      } catch (e) {
        const msg = e instanceof Error ? e.message : String(e);
        if (/already exists/i.test(msg)) continue; // migrazione già applicata
        throw e;
      }
    }
    console.log(`Migrazione applicata: ${dir}`);
  }

  // Seed admin
  const bcrypt = (await import("bcryptjs")).default;
  const password = process.env.MASTER_PASSWORD || "mattia2024";
  const passwordHash = await bcrypt.hash(password, 10);

  const existing = await db.execute("SELECT id FROM Admin LIMIT 1");
  if (existing.rows.length > 0) {
    await db.execute({
      sql: "UPDATE Admin SET name = ?, passwordHash = ? WHERE id = ?",
      args: ["Mattia Amitrano", passwordHash, existing.rows[0].id as number],
    });
    console.log("Admin aggiornato: Mattia Amitrano");
  } else {
    await db.execute({
      sql: "INSERT INTO Admin (name, passwordHash) VALUES (?, ?)",
      args: ["Mattia Amitrano", passwordHash],
    });
    console.log("Admin creato: Mattia Amitrano");
  }

  console.log("✅ Database Turso pronto.");
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
