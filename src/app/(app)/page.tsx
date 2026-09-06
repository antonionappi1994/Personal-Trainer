import { prisma } from "@/lib/prisma";
import {
  toDateKey,
  fromDateKey,
  parseStartsJson,
  slotStartsForDay,
} from "@/lib/schedule";
import { CalendarView } from "@/components/calendar-view";

export const dynamic = "force-dynamic";

function mondayOf(dateKey: string): Date {
  const d = fromDateKey(dateKey);
  const dow = d.getDay(); // 0 dom ... 6 sab
  const diff = dow === 0 ? -6 : 1 - dow;
  d.setDate(d.getDate() + diff);
  return d;
}

export default async function CalendarPage({
  searchParams,
}: {
  searchParams: Promise<{ date?: string }>;
}) {
  const params = await searchParams;
  const today = toDateKey(new Date());
  const dateKey =
    params.date && /^\d{4}-\d{2}-\d{2}$/.test(params.date) ? params.date : today;

  // Settimana (Lun-Dom) che contiene il giorno selezionato
  const monday = mondayOf(dateKey);
  const weekKeys: string[] = [];
  for (let i = 0; i < 7; i++) {
    const d = new Date(monday);
    d.setDate(monday.getDate() + i);
    weekKeys.push(toDateKey(d));
  }

  const [weekAppointments, clients, dayOverride] = await Promise.all([
    prisma.appointment.findMany({
      where: { date: { in: weekKeys } },
      include: { client: { select: { id: true, firstName: true, lastName: true } } },
      orderBy: [{ date: "asc" }, { startMin: "asc" }],
    }),
    prisma.client.findMany({
      orderBy: [{ lastName: "asc" }, { firstName: "asc" }],
      select: { id: true, firstName: true, lastName: true },
    }),
    prisma.daySchedule.findUnique({ where: { date: dateKey } }),
  ]);

  const customStarts = parseStartsJson(dayOverride?.starts);

  return (
    <CalendarView
      dateKey={dateKey}
      today={today}
      weekKeys={weekKeys}
      slotStarts={slotStartsForDay(customStarts)}
      hasCustomSchedule={customStarts !== null}
      appointments={weekAppointments.map((a) => ({
        id: a.id,
        date: a.date,
        startMin: a.startMin,
        durationMin: a.durationMin,
        notes: a.notes,
        clientId: a.clientId,
        clientName: `${a.client.firstName} ${a.client.lastName}`,
      }))}
      clients={clients.map((c) => ({
        id: c.id,
        name: `${c.firstName} ${c.lastName}`,
      }))}
    />
  );
}
