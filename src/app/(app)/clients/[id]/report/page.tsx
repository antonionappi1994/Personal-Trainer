import { notFound } from "next/navigation";
import { prisma } from "@/lib/prisma";
import { toDateKey } from "@/lib/schedule";
import { ReportView } from "@/components/report-view";

export const dynamic = "force-dynamic";

export default async function ClientReportPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  const clientId = Number(id);
  if (!Number.isInteger(clientId)) notFound();

  const today = toDateKey(new Date());

  const client = await prisma.client.findUnique({
    where: { id: clientId },
    include: {
      measurements: { orderBy: { date: "asc" } },
      appointments: {
        where: { date: { lte: today } },
        orderBy: [{ date: "asc" }, { startMin: "asc" }],
      },
    },
  });
  if (!client) notFound();

  return (
    <ReportView
      client={{
        id: client.id,
        firstName: client.firstName,
        lastName: client.lastName,
        phone: client.phone,
      }}
      measurements={client.measurements.map((m) => ({
        id: m.id,
        date: m.date,
        weightKg: m.weightKg,
        leanMassPct: m.leanMassPct,
        fatMassPct: m.fatMassPct,
        waterPct: m.waterPct,
      }))}
      pastAppointments={client.appointments.map((a) => ({
        id: a.id,
        date: a.date,
        startMin: a.startMin,
        durationMin: a.durationMin,
      }))}
      today={today}
    />
  );
}
