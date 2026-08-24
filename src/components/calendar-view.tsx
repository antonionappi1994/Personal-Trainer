"use client";

import { useEffect, useMemo, useState, useActionState } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import { ChevronLeft, ChevronRight, Plus, Trash2, Clock, CalendarX2 } from "lucide-react";
import { createAppointment, deleteAppointment } from "@/app/actions";
import {
  allSlotStarts,
  fitsOpeningWindow,
  isWorkingDay,
  minutesToLabel,
  formatDateIt,
  fromDateKey,
  toDateKey,
  DAY_NAMES_IT,
} from "@/lib/schedule";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import { Select } from "@/components/ui/select";
import { Textarea } from "@/components/ui/textarea";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogDescription,
} from "@/components/ui/dialog";
import { cn } from "@/lib/utils";

type Appointment = {
  id: number;
  date: string;
  startMin: number;
  durationMin: number;
  notes: string;
  clientId: number;
  clientName: string;
};

type ClientOption = { id: number; name: string };

export function CalendarView({
  dateKey,
  today,
  weekKeys,
  appointments,
  clients,
}: {
  dateKey: string;
  today: string;
  weekKeys: string[];
  appointments: Appointment[];
  clients: ClientOption[];
}) {
  const router = useRouter();
  const [dialogOpen, setDialogOpen] = useState(false);
  const [preselectedStart, setPreselectedStart] = useState<number | null>(null);

  const dayAppointments = useMemo(
    () => appointments.filter((a) => a.date === dateKey),
    [appointments, dateKey]
  );

  const countByDay = useMemo(() => {
    const map = new Map<string, number>();
    for (const a of appointments) map.set(a.date, (map.get(a.date) ?? 0) + 1);
    return map;
  }, [appointments]);

  const workingDay = isWorkingDay(dateKey);
  const slotStarts = allSlotStarts();

  // Mappa: minuto di inizio slot -> appuntamento che lo copre (se esiste)
  const coverage = useMemo(() => {
    const map = new Map<number, { appointment: Appointment; isStart: boolean }>();
    for (const a of dayAppointments) {
      for (let t = a.startMin; t < a.startMin + a.durationMin; t += 30) {
        map.set(t, { appointment: a, isStart: t === a.startMin });
      }
    }
    return map;
  }, [dayAppointments]);

  const shiftWeek = (weeks: number): string => {
    const d = fromDateKey(dateKey);
    d.setDate(d.getDate() + weeks * 7);
    return toDateKey(d);
  };

  const openNewAppointment = (startMin: number | null) => {
    setPreselectedStart(startMin);
    setDialogOpen(true);
  };

  return (
    <div className="space-y-4">
      {/* Navigazione settimana */}
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-extrabold tracking-tight">Calendario</h1>
        <div className="flex items-center gap-1">
          <Link
            href={`/?date=${shiftWeek(-1)}`}
            className="rounded-xl p-2 text-zinc-400 transition-colors hover:bg-zinc-900 hover:text-neon"
            aria-label="Settimana precedente"
          >
            <ChevronLeft className="h-5 w-5" />
          </Link>
          <Link
            href={`/?date=${today}`}
            className="rounded-xl px-3 py-1.5 text-sm font-medium text-zinc-400 transition-colors hover:bg-zinc-900 hover:text-neon"
          >
            Oggi
          </Link>
          <Link
            href={`/?date=${shiftWeek(1)}`}
            className="rounded-xl p-2 text-zinc-400 transition-colors hover:bg-zinc-900 hover:text-neon"
            aria-label="Settimana successiva"
          >
            <ChevronRight className="h-5 w-5" />
          </Link>
        </div>
      </div>

      {/* Striscia settimanale */}
      <div className="grid grid-cols-7 gap-1.5">
        {weekKeys.map((key) => {
          const d = fromDateKey(key);
          const open = isWorkingDay(key);
          const selected = key === dateKey;
          const count = countByDay.get(key) ?? 0;
          return (
            <Link
              key={key}
              href={open ? `/?date=${key}` : "#"}
              aria-disabled={!open}
              className={cn(
                "flex flex-col items-center rounded-xl border py-2 transition-colors",
                selected
                  ? "border-neon bg-neon-faint text-neon"
                  : open
                    ? "border-zinc-800 text-zinc-300 hover:border-zinc-600"
                    : "pointer-events-none border-zinc-900 text-zinc-700",
                key === today && !selected && "border-zinc-500"
              )}
            >
              <span className="text-[10px] font-medium uppercase">
                {DAY_NAMES_IT[d.getDay()].slice(0, 3)}
              </span>
              <span className="text-base font-bold">{d.getDate()}</span>
              <span
                className={cn(
                  "mt-0.5 h-1.5 w-1.5 rounded-full",
                  count > 0 ? "bg-neon" : "bg-transparent"
                )}
              />
            </Link>
          );
        })}
      </div>

      {/* Intestazione giorno */}
      <div className="flex items-center justify-between gap-2">
        <p className="text-sm font-semibold text-zinc-300">{formatDateIt(dateKey)}</p>
        {workingDay && (
          <Button size="sm" onClick={() => openNewAppointment(null)}>
            <Plus className="h-4 w-4" />
            Nuovo
          </Button>
        )}
      </div>

      {/* Slot del giorno */}
      {!workingDay ? (
        <div className="flex flex-col items-center gap-3 rounded-2xl border border-zinc-800 bg-zinc-950/60 py-14 text-center">
          <CalendarX2 className="h-10 w-10 text-zinc-600" />
          <p className="font-semibold text-zinc-300">Studio chiuso</p>
          <p className="max-w-xs text-sm text-zinc-500">
            Sabato, domenica e festivi non sono prenotabili. Apertura: Lun-Ven
            08:30-13:00 / 15:30-21:30.
          </p>
        </div>
      ) : (
        <div className="space-y-1.5">
          {slotStarts.map((start, i) => {
            const covered = coverage.get(start);
            const pauseBefore = i > 0 && start - slotStarts[i - 1] > 30;

            return (
              <div key={start}>
                {pauseBefore && (
                  <div className="my-3 flex items-center gap-3 text-[11px] uppercase tracking-widest text-zinc-600">
                    <div className="h-px flex-1 bg-zinc-900" />
                    Pausa 13:00 - 15:30
                    <div className="h-px flex-1 bg-zinc-900" />
                  </div>
                )}

                {covered ? (
                  covered.isStart ? (
                    <div
                      className={cn(
                        "flex items-center gap-3 rounded-xl border border-neon/40 bg-neon-faint px-4",
                        covered.appointment.durationMin === 60 ? "py-4" : "py-2.5"
                      )}
                    >
                      <span className="w-12 shrink-0 text-sm font-bold text-neon">
                        {minutesToLabel(start)}
                      </span>
                      <div className="min-w-0 flex-1">
                        <Link
                          href={`/clients/${covered.appointment.clientId}`}
                          className="block truncate font-semibold text-white hover:text-neon"
                        >
                          {covered.appointment.clientName}
                        </Link>
                        <p className="flex items-center gap-1 text-xs text-zinc-400">
                          <Clock className="h-3 w-3" />
                          {minutesToLabel(start)} -{" "}
                          {minutesToLabel(start + covered.appointment.durationMin)} ·{" "}
                          {covered.appointment.durationMin} min
                          {covered.appointment.notes && ` · ${covered.appointment.notes}`}
                        </p>
                      </div>
                      <form
                        action={deleteAppointment}
                        onSubmit={(e) => {
                          if (!confirm("Eliminare questo appuntamento?")) e.preventDefault();
                        }}
                      >
                        <input type="hidden" name="id" value={covered.appointment.id} />
                        <button
                          type="submit"
                          aria-label="Elimina appuntamento"
                          className="cursor-pointer rounded-lg p-2 text-zinc-500 transition-colors hover:bg-red-950/50 hover:text-red-400"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </form>
                    </div>
                  ) : null // slot coperto dalla seconda metà di un appuntamento da 60'
                ) : (
                  <button
                    onClick={() => openNewAppointment(start)}
                    className="group flex w-full cursor-pointer items-center gap-3 rounded-xl border border-dashed border-zinc-800 px-4 py-2.5 text-left transition-colors hover:border-neon/60 hover:bg-neon-faint"
                  >
                    <span className="w-12 shrink-0 text-sm font-medium text-zinc-500 group-hover:text-neon">
                      {minutesToLabel(start)}
                    </span>
                    <span className="text-sm text-zinc-600 group-hover:text-zinc-300">
                      Libero
                    </span>
                    <Plus className="ml-auto h-4 w-4 text-zinc-700 group-hover:text-neon" />
                  </button>
                )}
              </div>
            );
          })}
        </div>
      )}

      <NewAppointmentDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        dateKey={dateKey}
        clients={clients}
        dayAppointments={dayAppointments}
        preselectedStart={preselectedStart}
        onCreated={() => {
          setDialogOpen(false);
          router.refresh();
        }}
      />
    </div>
  );
}

function NewAppointmentDialog({
  open,
  onOpenChange,
  dateKey,
  clients,
  dayAppointments,
  preselectedStart,
  onCreated,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  dateKey: string;
  clients: ClientOption[];
  dayAppointments: Appointment[];
  preselectedStart: number | null;
  onCreated: () => void;
}) {
  const [duration, setDuration] = useState<30 | 60>(60);
  const [state, formAction, pending] = useActionState(createAppointment, {});

  // Slot liberi per la durata scelta (senza sovrapposizioni e dentro gli orari)
  const freeStarts = useMemo(() => {
    return allSlotStarts().filter((start) => {
      if (!fitsOpeningWindow(start, duration)) return false;
      const end = start + duration;
      return !dayAppointments.some(
        (a) => start < a.startMin + a.durationMin && a.startMin < end
      );
    });
  }, [duration, dayAppointments]);

  useEffect(() => {
    if (state.ok) onCreated();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [state]);

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Nuovo appuntamento</DialogTitle>
          <DialogDescription>{formatDateIt(dateKey)}</DialogDescription>
        </DialogHeader>

        {clients.length === 0 ? (
          <div className="space-y-4">
            <p className="text-sm text-zinc-400">
              Non hai ancora clienti in rubrica. Aggiungi prima un cliente.
            </p>
            <Link
              href="/clients"
              className="inline-flex h-11 w-full items-center justify-center rounded-xl bg-neon px-5 text-sm font-semibold text-black transition-colors hover:bg-neon-dim"
            >
              Vai alla rubrica clienti
            </Link>
          </div>
        ) : (
          <form action={formAction} className="space-y-4">
            <input type="hidden" name="date" value={dateKey} />

            <div className="space-y-2">
              <Label htmlFor="clientId">Cliente</Label>
              <Select id="clientId" name="clientId" required defaultValue="">
                <option value="" disabled>
                  Seleziona cliente…
                </option>
                {clients.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </Select>
            </div>

            <div className="space-y-2">
              <Label>Durata</Label>
              <div className="grid grid-cols-2 gap-2">
                {([30, 60] as const).map((d) => (
                  <button
                    key={d}
                    type="button"
                    onClick={() => setDuration(d)}
                    className={cn(
                      "cursor-pointer rounded-xl border py-2.5 text-sm font-semibold transition-colors",
                      duration === d
                        ? "border-neon bg-neon-faint text-neon"
                        : "border-zinc-800 text-zinc-400 hover:border-zinc-600"
                    )}
                  >
                    {d === 30 ? "30 minuti" : "1 ora"}
                  </button>
                ))}
              </div>
              <input type="hidden" name="durationMin" value={duration} />
            </div>

            <div className="space-y-2">
              <Label htmlFor="startMin">Orario</Label>
              <Select
                id="startMin"
                name="startMin"
                required
                key={`${duration}-${preselectedStart}`}
                defaultValue={
                  preselectedStart !== null && freeStarts.includes(preselectedStart)
                    ? String(preselectedStart)
                    : ""
                }
              >
                <option value="" disabled>
                  Seleziona orario…
                </option>
                {freeStarts.map((s) => (
                  <option key={s} value={s}>
                    {minutesToLabel(s)} - {minutesToLabel(s + duration)}
                  </option>
                ))}
              </Select>
              {freeStarts.length === 0 && (
                <p className="text-xs text-amber-400">
                  Nessuno slot libero da {duration} minuti in questo giorno.
                </p>
              )}
            </div>

            <div className="space-y-2">
              <Label htmlFor="notes">Note (opzionale)</Label>
              <Textarea
                id="notes"
                name="notes"
                placeholder="Es. seduta gambe, valutazione…"
                className="min-h-[60px]"
              />
            </div>

            {state.error && (
              <p className="rounded-xl border border-red-900/60 bg-red-950/40 px-4 py-3 text-sm text-red-400">
                {state.error}
              </p>
            )}

            <Button type="submit" className="w-full" disabled={pending || freeStarts.length === 0}>
              {pending ? "Salvataggio…" : "Salva appuntamento"}
            </Button>
          </form>
        )}
      </DialogContent>
    </Dialog>
  );
}
