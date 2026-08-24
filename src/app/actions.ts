"use server";

import { redirect } from "next/navigation";
import { revalidatePath } from "next/cache";
import bcrypt from "bcryptjs";
import { prisma } from "@/lib/prisma";
import { createSession, destroySession } from "@/lib/auth";
import { fitsOpeningWindow, isWorkingDay } from "@/lib/schedule";

// ---------- AUTH ----------

export async function login(
  _prevState: { error?: string },
  formData: FormData
): Promise<{ error?: string }> {
  const password = String(formData.get("password") ?? "");
  if (!password) return { error: "Inserisci la password" };

  const admin = await prisma.admin.findFirst();
  if (!admin) return { error: "Nessun account configurato. Esegui il seed del database." };

  const valid = await bcrypt.compare(password, admin.passwordHash);
  if (!valid) return { error: "Password errata" };

  await createSession();
  redirect("/");
}

export async function logout(): Promise<void> {
  await destroySession();
  redirect("/login");
}

// ---------- CLIENTI ----------

export async function createClient(
  _prevState: { error?: string },
  formData: FormData
): Promise<{ error?: string }> {
  const firstName = String(formData.get("firstName") ?? "").trim();
  const lastName = String(formData.get("lastName") ?? "").trim();
  const phone = String(formData.get("phone") ?? "").trim();
  const notes = String(formData.get("notes") ?? "").trim();

  if (!firstName || !lastName) return { error: "Nome e cognome sono obbligatori" };

  const client = await prisma.client.create({
    data: { firstName, lastName, phone, notes },
  });
  revalidatePath("/clients");
  redirect(`/clients/${client.id}`);
}

export async function updateClient(
  _prevState: { error?: string; ok?: boolean },
  formData: FormData
): Promise<{ error?: string; ok?: boolean }> {
  const id = Number(formData.get("id"));
  const firstName = String(formData.get("firstName") ?? "").trim();
  const lastName = String(formData.get("lastName") ?? "").trim();
  const phone = String(formData.get("phone") ?? "").trim();
  const notes = String(formData.get("notes") ?? "").trim();

  if (!id || !firstName || !lastName) return { error: "Nome e cognome sono obbligatori" };

  await prisma.client.update({
    where: { id },
    data: { firstName, lastName, phone, notes },
  });
  revalidatePath(`/clients/${id}`);
  revalidatePath("/clients");
  return { ok: true };
}

export async function deleteClient(formData: FormData): Promise<void> {
  const id = Number(formData.get("id"));
  if (!id) return;
  await prisma.client.delete({ where: { id } });
  revalidatePath("/clients");
  redirect("/clients");
}

// ---------- APPUNTAMENTI ----------

export async function createAppointment(
  _prevState: { error?: string; ok?: boolean },
  formData: FormData
): Promise<{ error?: string; ok?: boolean }> {
  const clientId = Number(formData.get("clientId"));
  const date = String(formData.get("date") ?? "");
  const startMin = Number(formData.get("startMin"));
  const durationMin = Number(formData.get("durationMin"));
  const notes = String(formData.get("notes") ?? "").trim();

  if (!clientId) return { error: "Seleziona un cliente" };
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return { error: "Data non valida" };
  if (durationMin !== 30 && durationMin !== 60)
    return { error: "La durata deve essere di 30 o 60 minuti" };
  if (!isWorkingDay(date))
    return { error: "Lo studio è chiuso in questo giorno (weekend o festivo)" };
  if (!fitsOpeningWindow(startMin, durationMin))
    return { error: "L'orario è fuori dagli orari di apertura (08:30-13:00 / 15:30-21:30)" };

  // Controllo sovrapposizioni
  const sameDay = await prisma.appointment.findMany({ where: { date } });
  const end = startMin + durationMin;
  const overlap = sameDay.some(
    (a) => startMin < a.startMin + a.durationMin && a.startMin < end
  );
  if (overlap) return { error: "Lo slot selezionato è già occupato" };

  await prisma.appointment.create({
    data: { clientId, date, startMin, durationMin, notes },
  });
  revalidatePath("/");
  return { ok: true };
}

export async function deleteAppointment(formData: FormData): Promise<void> {
  const id = Number(formData.get("id"));
  if (!id) return;
  await prisma.appointment.delete({ where: { id } });
  revalidatePath("/");
}

// ---------- MISURAZIONI ----------

export async function createMeasurement(
  _prevState: { error?: string; ok?: boolean },
  formData: FormData
): Promise<{ error?: string; ok?: boolean }> {
  const clientId = Number(formData.get("clientId"));
  const date = String(formData.get("date") ?? "");
  const weightKg = Number(String(formData.get("weightKg")).replace(",", "."));
  const leanMassPct = Number(String(formData.get("leanMassPct")).replace(",", "."));
  const fatMassPct = Number(String(formData.get("fatMassPct")).replace(",", "."));
  const waterPct = Number(String(formData.get("waterPct")).replace(",", "."));

  if (!clientId) return { error: "Cliente non valido" };
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return { error: "Data non valida" };
  if (!isFinite(weightKg) || weightKg <= 0) return { error: "Peso non valido" };
  for (const [label, v] of [
    ["Massa magra", leanMassPct],
    ["Massa grassa", fatMassPct],
    ["Acqua corporea", waterPct],
  ] as const) {
    if (!isFinite(v) || v < 0 || v > 100)
      return { error: `${label}: inserisci una percentuale tra 0 e 100` };
  }

  await prisma.measurement.create({
    data: { clientId, date, weightKg, leanMassPct, fatMassPct, waterPct },
  });
  revalidatePath(`/clients/${clientId}`);
  return { ok: true };
}

export async function deleteMeasurement(formData: FormData): Promise<void> {
  const id = Number(formData.get("id"));
  const clientId = Number(formData.get("clientId"));
  if (!id) return;
  await prisma.measurement.delete({ where: { id } });
  revalidatePath(`/clients/${clientId}`);
}
