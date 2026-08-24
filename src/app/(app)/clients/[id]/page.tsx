import { notFound } from "next/navigation";
import { prisma } from "@/lib/prisma";
import { toDateKey } from "@/lib/schedule";
import { ClientDetail } from "@/components/client-detail";

export const dynamic = "force-dynamic";

export default async function ClientDetailPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  const clientId = Number(id);
  if (!Number.isInteger(clientId)) notFound();

  const client = await prisma.client.findUnique({
    where: { id: clientId },
    include: {
      measurements: { orderBy: { date: "asc" } },
      appointments: { orderBy: [{ date: "desc" }, { startMin: "desc" }] },
    },
  });
  if (!client) notFound();

  const today = toDateKey(new Date());

  return (
    <ClientDetail
      client={{
        id: client.id,
        firstName: client.firstName,
        lastName: client.lastName,
        phone: client.phone,
        notes: client.notes,
      }}
      measurements={client.measurements.map((m) => ({
        id: m.id,
        date: m.date,
        weightKg: m.weightKg,
        leanMassPct: m.leanMassPct,
        fatMassPct: m.fatMassPct,
        waterPct: m.waterPct,
      }))}
      appointments={client.appointments.map((a) => ({
        id: a.id,
        date: a.date,
        startMin: a.startMin,
        durationMin: a.durationMin,
        notes: a.notes,
      }))}
      today={today}
    />
  );
}
