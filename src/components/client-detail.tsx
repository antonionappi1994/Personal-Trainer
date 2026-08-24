"use client";

import { useEffect, useMemo, useState, useActionState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ArrowLeft,
  Phone,
  Pencil,
  Plus,
  Trash2,
  FileText,
  Scale,
  CalendarDays,
} from "lucide-react";
import {
  updateClient,
  deleteClient,
  createMeasurement,
  deleteMeasurement,
} from "@/app/actions";
import {
  minutesToLabel,
  formatDateShortIt,
  formatDateIt,
} from "@/lib/schedule";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogDescription,
} from "@/components/ui/dialog";
import {
  WeightChart,
  CompositionChart,
  type MeasurementPoint,
} from "@/components/measurement-charts";

type ClientData = {
  id: number;
  firstName: string;
  lastName: string;
  phone: string;
  notes: string;
};

type Measurement = MeasurementPoint & { id: number };

type Appointment = {
  id: number;
  date: string;
  startMin: number;
  durationMin: number;
  notes: string;
};

export function ClientDetail({
  client,
  measurements,
  appointments,
  today,
}: {
  client: ClientData;
  measurements: Measurement[];
  appointments: Appointment[];
  today: string;
}) {
  const router = useRouter();
  const [editOpen, setEditOpen] = useState(false);
  const [measureOpen, setMeasureOpen] = useState(false);

  const past = useMemo(
    () => appointments.filter((a) => a.date <= today),
    [appointments, today]
  );
  const upcoming = useMemo(
    () => appointments.filter((a) => a.date > today).reverse(),
    [appointments, today]
  );

  const latest = measurements.at(-1);
  const first = measurements[0];

  return (
    <div className="space-y-5">
      {/* Intestazione */}
      <div className="flex items-start justify-between gap-3">
        <div className="flex items-center gap-3">
          <Link
            href="/clients"
            className="rounded-xl p-2 text-zinc-400 transition-colors hover:bg-zinc-900 hover:text-neon"
            aria-label="Torna alla rubrica"
          >
            <ArrowLeft className="h-5 w-5" />
          </Link>
          <div>
            <h1 className="text-xl font-extrabold tracking-tight">
              {client.firstName} {client.lastName}
            </h1>
            {client.phone && (
              <a
                href={`tel:${client.phone}`}
                className="mt-0.5 inline-flex items-center gap-1.5 text-sm text-zinc-400 hover:text-neon"
              >
                <Phone className="h-3.5 w-3.5" />
                {client.phone}
              </a>
            )}
          </div>
        </div>
        <div className="flex gap-2">
          <Button variant="outline" size="sm" onClick={() => setEditOpen(true)}>
            <Pencil className="h-4 w-4" />
            <span className="hidden sm:inline">Modifica</span>
          </Button>
          <Link href={`/clients/${client.id}/report`}>
            <Button size="sm">
              <FileText className="h-4 w-4" />
              <span className="hidden sm:inline">Genera Scheda/Report</span>
              <span className="sm:hidden">Report</span>
            </Button>
          </Link>
        </div>
      </div>

      {client.notes && (
        <p className="rounded-xl border border-zinc-800 bg-zinc-950/60 px-4 py-3 text-sm text-zinc-300 whitespace-pre-wrap">
          {client.notes}
        </p>
      )}

      {/* Riepilogo rapido */}
      {latest && (
        <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
          {(
            [
              ["Peso", `${latest.weightKg} kg`, first ? latest.weightKg - first.weightKg : 0, "kg"],
              ["Massa magra", `${latest.leanMassPct}%`, first ? latest.leanMassPct - first.leanMassPct : 0, "%"],
              ["Massa grassa", `${latest.fatMassPct}%`, first ? latest.fatMassPct - first.fatMassPct : 0, "%"],
              ["Acqua", `${latest.waterPct}%`, first ? latest.waterPct - first.waterPct : 0, "%"],
            ] as [string, string, number, string][]
          ).map(([label, value, delta, unit]) => (
            <div
              key={label}
              className="rounded-2xl border border-zinc-800 bg-zinc-950/60 px-4 py-3"
            >
              <p className="text-[11px] uppercase tracking-wider text-zinc-500">{label}</p>
              <p className="mt-1 text-lg font-bold text-neon">{value}</p>
              {measurements.length > 1 && (
                <p className="text-xs text-zinc-500">
                  {delta > 0 ? "+" : ""}
                  {delta.toFixed(1)} {unit} dall&apos;inizio
                </p>
              )}
            </div>
          ))}
        </div>
      )}

      {/* Parametri fisici */}
      <Card>
        <CardHeader className="flex-row items-center justify-between space-y-0">
          <CardTitle className="flex items-center gap-2">
            <Scale className="h-5 w-5 text-neon" />
            Parametri fisici
          </CardTitle>
          <Button size="sm" onClick={() => setMeasureOpen(true)}>
            <Plus className="h-4 w-4" />
            Misurazione
          </Button>
        </CardHeader>
        <CardContent className="space-y-6">
          {measurements.length === 0 ? (
            <p className="py-6 text-center text-sm text-zinc-500">
              Nessuna misurazione registrata. Aggiungi la prima per iniziare a
              tracciare i progressi.
            </p>
          ) : (
            <>
              <div>
                <p className="mb-1 text-sm font-semibold text-zinc-300">Peso (kg)</p>
                <WeightChart measurements={measurements} />
              </div>
              <div>
                <p className="mb-1 text-sm font-semibold text-zinc-300">
                  Composizione corporea (%)
                </p>
                <CompositionChart measurements={measurements} />
              </div>

              {/* Tabella misurazioni */}
              <div className="overflow-x-auto">
                <table className="w-full min-w-[520px] text-sm">
                  <thead>
                    <tr className="border-b border-zinc-800 text-left text-xs uppercase tracking-wider text-zinc-500">
                      <th className="py-2 pr-3">Data</th>
                      <th className="py-2 pr-3">Peso</th>
                      <th className="py-2 pr-3">Magra</th>
                      <th className="py-2 pr-3">Grassa</th>
                      <th className="py-2 pr-3">Acqua</th>
                      <th className="py-2" />
                    </tr>
                  </thead>
                  <tbody>
                    {[...measurements].reverse().map((m) => (
                      <tr key={m.id} className="border-b border-zinc-900">
                        <td className="py-2.5 pr-3 font-medium">
                          {formatDateShortIt(m.date)}
                        </td>
                        <td className="py-2.5 pr-3">{m.weightKg} kg</td>
                        <td className="py-2.5 pr-3">{m.leanMassPct}%</td>
                        <td className="py-2.5 pr-3">{m.fatMassPct}%</td>
                        <td className="py-2.5 pr-3">{m.waterPct}%</td>
                        <td className="py-2.5 text-right">
                          <form
                            action={deleteMeasurement}
                            onSubmit={(e) => {
                              if (!confirm("Eliminare questa misurazione?"))
                                e.preventDefault();
                            }}
                            className="inline"
                          >
                            <input type="hidden" name="id" value={m.id} />
                            <input type="hidden" name="clientId" value={client.id} />
                            <button
                              type="submit"
                              aria-label="Elimina misurazione"
                              className="cursor-pointer rounded-lg p-1.5 text-zinc-600 transition-colors hover:bg-red-950/50 hover:text-red-400"
                            >
                              <Trash2 className="h-4 w-4" />
                            </button>
                          </form>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </CardContent>
      </Card>

      {/* Appuntamenti */}
      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <CalendarDays className="h-5 w-5 text-neon" />
            Appuntamenti
          </CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          {upcoming.length > 0 && (
            <div>
              <p className="mb-2 text-xs uppercase tracking-wider text-zinc-500">
                Prossimi
              </p>
              <ul className="space-y-1.5">
                {upcoming.map((a) => (
                  <li
                    key={a.id}
                    className="flex items-center justify-between rounded-xl border border-neon/30 bg-neon-faint px-4 py-2.5 text-sm"
                  >
                    <span className="font-medium">{formatDateIt(a.date)}</span>
                    <span className="text-zinc-400">
                      {minutesToLabel(a.startMin)} -{" "}
                      {minutesToLabel(a.startMin + a.durationMin)}
                    </span>
                  </li>
                ))}
              </ul>
            </div>
          )}
          <div>
            <p className="mb-2 text-xs uppercase tracking-wider text-zinc-500">
              Storico presenze ({past.length})
            </p>
            {past.length === 0 ? (
              <p className="py-4 text-center text-sm text-zinc-500">
                Nessun allenamento svolto finora.
              </p>
            ) : (
              <ul className="max-h-72 space-y-1.5 overflow-y-auto pr-1">
                {past.map((a) => (
                  <li
                    key={a.id}
                    className="flex items-center justify-between rounded-xl border border-zinc-800 px-4 py-2.5 text-sm"
                  >
                    <span>{formatDateShortIt(a.date)}</span>
                    <span className="text-zinc-500">
                      {minutesToLabel(a.startMin)} -{" "}
                      {minutesToLabel(a.startMin + a.durationMin)} · {a.durationMin} min
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </CardContent>
      </Card>

      {/* Zona pericolosa */}
      <form
        action={deleteClient}
        onSubmit={(e) => {
          if (
            !confirm(
              "Eliminare definitivamente questo cliente? Verranno rimossi anche appuntamenti e misurazioni."
            )
          )
            e.preventDefault();
        }}
        className="flex justify-center pb-4"
      >
        <input type="hidden" name="id" value={client.id} />
        <Button type="submit" variant="destructive" size="sm">
          <Trash2 className="h-4 w-4" />
          Elimina cliente
        </Button>
      </form>

      <EditClientDialog
        open={editOpen}
        onOpenChange={setEditOpen}
        client={client}
        onSaved={() => {
          setEditOpen(false);
          router.refresh();
        }}
      />
      <NewMeasurementDialog
        open={measureOpen}
        onOpenChange={setMeasureOpen}
        clientId={client.id}
        today={today}
        onSaved={() => {
          setMeasureOpen(false);
          router.refresh();
        }}
      />
    </div>
  );
}

function EditClientDialog({
  open,
  onOpenChange,
  client,
  onSaved,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  client: ClientData;
  onSaved: () => void;
}) {
  const [state, formAction, pending] = useActionState(updateClient, {});

  useEffect(() => {
    if (state.ok) onSaved();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [state]);

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Modifica cliente</DialogTitle>
          <DialogDescription>Aggiorna i dati anagrafici.</DialogDescription>
        </DialogHeader>
        <form action={formAction} className="space-y-4">
          <input type="hidden" name="id" value={client.id} />
          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-2">
              <Label htmlFor="edit-firstName">Nome *</Label>
              <Input
                id="edit-firstName"
                name="firstName"
                required
                defaultValue={client.firstName}
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="edit-lastName">Cognome *</Label>
              <Input
                id="edit-lastName"
                name="lastName"
                required
                defaultValue={client.lastName}
              />
            </div>
          </div>
          <div className="space-y-2">
            <Label htmlFor="edit-phone">Telefono</Label>
            <Input
              id="edit-phone"
              name="phone"
              type="tel"
              inputMode="tel"
              defaultValue={client.phone}
            />
          </div>
          <div className="space-y-2">
            <Label htmlFor="edit-notes">Note</Label>
            <Textarea id="edit-notes" name="notes" defaultValue={client.notes} />
          </div>
          {state.error && (
            <p className="rounded-xl border border-red-900/60 bg-red-950/40 px-4 py-3 text-sm text-red-400">
              {state.error}
            </p>
          )}
          <Button type="submit" className="w-full" disabled={pending}>
            {pending ? "Salvataggio…" : "Salva modifiche"}
          </Button>
        </form>
      </DialogContent>
    </Dialog>
  );
}

function NewMeasurementDialog({
  open,
  onOpenChange,
  clientId,
  today,
  onSaved,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  clientId: number;
  today: string;
  onSaved: () => void;
}) {
  const [state, formAction, pending] = useActionState(createMeasurement, {});

  useEffect(() => {
    if (state.ok) onSaved();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [state]);

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Nuova misurazione</DialogTitle>
          <DialogDescription>
            Registra i parametri fisici rilevati.
          </DialogDescription>
        </DialogHeader>
        <form action={formAction} className="space-y-4">
          <input type="hidden" name="clientId" value={clientId} />
          <div className="space-y-2">
            <Label htmlFor="m-date">Data misurazione *</Label>
            <Input id="m-date" name="date" type="date" required defaultValue={today} />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-2">
              <Label htmlFor="m-weight">Peso (kg) *</Label>
              <Input
                id="m-weight"
                name="weightKg"
                type="number"
                step="0.1"
                min="1"
                inputMode="decimal"
                required
                placeholder="75.5"
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="m-lean">Massa magra (%) *</Label>
              <Input
                id="m-lean"
                name="leanMassPct"
                type="number"
                step="0.1"
                min="0"
                max="100"
                inputMode="decimal"
                required
                placeholder="62.0"
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="m-fat">Massa grassa (%) *</Label>
              <Input
                id="m-fat"
                name="fatMassPct"
                type="number"
                step="0.1"
                min="0"
                max="100"
                inputMode="decimal"
                required
                placeholder="18.0"
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="m-water">Acqua corporea (%) *</Label>
              <Input
                id="m-water"
                name="waterPct"
                type="number"
                step="0.1"
                min="0"
                max="100"
                inputMode="decimal"
                required
                placeholder="55.0"
              />
            </div>
          </div>
          {state.error && (
            <p className="rounded-xl border border-red-900/60 bg-red-950/40 px-4 py-3 text-sm text-red-400">
              {state.error}
            </p>
          )}
          <Button type="submit" className="w-full" disabled={pending}>
            {pending ? "Salvataggio…" : "Salva misurazione"}
          </Button>
        </form>
      </DialogContent>
    </Dialog>
  );
}
