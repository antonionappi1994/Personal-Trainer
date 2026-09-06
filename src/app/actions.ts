"use server";

import { redirect } from "next/navigation";
import { revalidatePath } from "next/cache";
import bcrypt from "bcryptjs";
import { prisma } from "@/lib/prisma";
import { createSession, destroySession } from "@/lib/auth";
import {
  allSlotStarts,
  isWorkingDay,
  parseStartsJson,
  shiftDaySchedule,
  slotStartsForDay,
  timeStringToMinutes,
  SLOT_DURATION,
} from "@/lib/schedule";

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
  const durationMin = SLOT_DURATION; // turni fissi da 1 ora
  const notes = String(formData.get("notes") ?? "").trim();

  if (!clientId) return { error: "Seleziona un cliente" };
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return { error: "Data non valida" };
  if (!isWorkingDay(date))
    return { error: "Lo studio è chiuso in questo giorno (weekend o festivo)" };

  const dayOverride = await prisma.daySchedule.findUnique({ where: { date } });
  const dayStarts = slotStartsForDay(parseStartsJson(dayOverride?.starts));
  if (!dayStarts.includes(startMin))
    return { error: "Seleziona un turno valido tra quelli del giorno" };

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

// ---------- ORARI DEL GIORNO ----------

/**
 * Applica un nuovo layout di turni a un giorno: sposta gli appuntamenti
 * esistenti sul turno corrispondente (secondo `moves`: vecchio orario →
 * nuovo orario) e salva (o rimuove) l'override.
 */
async function applyDaySchedule(
  date: string,
  moves: Record<number, number>,
  newStarts: number[]
) {
  const appointments = await prisma.appointment.findMany({ where: { date } });
  for (const a of appointments) {
    const next = moves[a.startMin];
    if (next !== undefined && next !== a.startMin) {
      await prisma.appointment.update({
        where: { id: a.id },
        data: { startMin: next },
      });
    }
  }

  const isDefault =
    JSON.stringify(newStarts) === JSON.stringify(allSlotStarts());
  if (isDefault) {
    await prisma.daySchedule.deleteMany({ where: { date } });
  } else {
    await prisma.daySchedule.upsert({
      where: { date },
      update: { starts: JSON.stringify(newStarts) },
      create: { date, starts: JSON.stringify(newStarts) },
    });
  }
}

export async function updateDaySchedule(
  _prevState: { error?: string; ok?: boolean },
  formData: FormData
): Promise<{ error?: string; ok?: boolean }> {
  const date = String(formData.get("date") ?? "");
  const turnoIndex = Number(formData.get("turnoIndex"));
  const newStart = timeStringToMinutes(String(formData.get("newStart") ?? ""));

  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return { error: "Data non valida" };
  if (!isWorkingDay(date)) return { error: "Lo studio è chiuso in questo giorno" };
  if (newStart === null) return { error: "Orario non valido" };
  if (!Number.isInteger(turnoIndex)) return { error: "Turno non valido" };

  const [override, appointments] = await Promise.all([
    prisma.daySchedule.findUnique({ where: { date } }),
    prisma.appointment.findMany({ where: { date }, select: { startMin: true } }),
  ]);
  const currentStarts = slotStartsForDay(parseStartsJson(override?.starts));
  const bookedStarts = new Set(appointments.map((a) => a.startMin));

  const result = shiftDaySchedule(currentStarts, turnoIndex, newStart, bookedStarts);
  if ("error" in result) return { error: result.error };

  await applyDaySchedule(date, result.moves, result.starts);
  revalidatePath("/");
  return { ok: true };
}

export async function resetDaySchedule(
  _prevState: { error?: string; ok?: boolean },
  formData: FormData
): Promise<{ error?: string; ok?: boolean }> {
  const date = String(formData.get("date") ?? "");
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return { error: "Data non valida" };

  const override = await prisma.daySchedule.findUnique({ where: { date } });
  const currentStarts = parseStartsJson(override?.starts);
  if (!currentStarts) return { ok: true }; // già orari standard

  // Ogni turno del layout personalizzato torna al turno standard con lo
  // stesso numero (il layout custom non può avere più turni dello standard)
  const defaults = allSlotStarts();
  const moves: Record<number, number> = {};
  currentStarts.forEach((start, i) => {
    if (defaults[i] !== undefined) moves[start] = defaults[i];
  });

  await applyDaySchedule(date, moves, defaults);
  revalidatePath("/");
  return { ok: true };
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
