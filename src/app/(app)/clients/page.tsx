import { prisma } from "@/lib/prisma";
import { ClientsList } from "@/components/clients-list";

export const dynamic = "force-dynamic";

export default async function ClientsPage() {
  const clients = await prisma.client.findMany({
    orderBy: [{ lastName: "asc" }, { firstName: "asc" }],
    include: {
      _count: { select: { appointments: true, measurements: true } },
    },
  });

  return (
    <ClientsList
      clients={clients.map((c) => ({
        id: c.id,
        firstName: c.firstName,
        lastName: c.lastName,
        phone: c.phone,
        appointmentsCount: c._count.appointments,
        measurementsCount: c._count.measurements,
      }))}
    />
  );
}
