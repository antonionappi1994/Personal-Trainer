"use client";

import { useEffect, useMemo, useState, useActionState, useTransition } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import {
  ChevronLeft,
  ChevronRight,
  Plus,
  Trash2,
  Clock,
  CalendarX2,
  Loader2,
  Pencil,
  RotateCcw,
} from "lucide-react";
import {
  createAppointment,
  deleteAppointment,
  updateDaySchedule,
  resetDaySchedule,
} from "@/app/actions";
import {
  shiftDaySchedule,
  SLOT_DURATION,
  isWorkingDay,
  minutesToLabel,
  formatDateIt,
  fromDateKey,
  toDateKey,
  DAY_NAMES_IT,
  MONTH_NAMES_IT,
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

/** Etichetta compatta della settimana, es. "24 - 30 Ago" o "28 Set - 4 Ott" */
function weekRangeLabel(weekKeys: string[]): string {
  const a = fromDateKey(weekKeys[0]);
  const b = fromDateKey(weekKeys[weekKeys.length - 1]);
  const mA = MONTH_NAMES_IT[a.getMonth()].slice(0, 3);
  const mB = MONTH_NAMES_IT[b.getMonth()].slice(0, 3);
  return a.getMonth() === b.getMonth()
    ? `${a.getDate()} - ${b.getDate()} ${mB}`
    : `${a.getDate()} ${mA} - ${b.getDate()} ${mB}`;
}

export function CalendarView({
  dateKey,
  today,
  weekKeys,
  slotStarts,
  hasCustomSchedule,
  appointments,
  clients,
}: {
  dateKey: string;
  today: string;
  weekKeys: string[];
  slotStarts: number[];
  hasCustomSchedule: boolean;
  appointments: Appointment[];
  clients: ClientOption[];
}) {
  const router = useRouter();
  const [dialogOpen, setDialogOpen] = useState(false);
  const [preselectedStart, setPreselectedStart] = useState<number | null>(null);

  // Navigazione con feedback immediato: spinner sul controllo premuto
  // e velo di caricamento sulla lista turni finché non arriva il nuovo giorno
  const [isPending, startTransition] = useTransition();
  const [pendingNav, setPendingNav] = useState<string | null>(null);

  const navigateTo = (key: string, tag: string) => {
    setPendingNav(tag);
    startTransition(() => router.push(`/?date=${key}`));
  };

  useEffect(() => {
    if (!isPending) setPendingNav(null);
  }, [isPending]);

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
  const [editTurnoIndex, setEditTurnoIndex] = useState<number | null>(null);

  // Appuntamento che occupa un turno (sovrapposizione con [start, start+60))
  const appointmentAt = (start: number): Appointment | undefined =>
    dayAppointments.find(
      (a) => start < a.startMin + a.durationMin && a.startMin < start + SLOT_DURATION
    );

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
      <h1 className="text-xl font-extrabold tracking-tight">Calendario</h1>

      {/* Navigazione settimana */}
      <div className="flex items-stretch gap-2">
        <button
          onClick={() => navigateTo(shiftWeek(-1), "prev")}
          aria-label="Settimana precedente"
          className={cn(
            "flex h-12 w-14 shrink-0 cursor-pointer items-center justify-center rounded-xl border bg-zinc-950 transition-colors active:scale-95 active:bg-neon-faint",
            pendingNav === "prev"
              ? "border-neon text-neon"
              : "border-zinc-700 text-zinc-200 hover:border-neon hover:text-neon"
          )}
        >
          {pendingNav === "prev" ? (
            <Loader2 className="h-6 w-6 animate-spin" />
          ) : (
            <ChevronLeft className="h-6 w-6" />
          )}
        </button>
        <button
          onClick={() => navigateTo(today, "today")}
          className={cn(
            "flex h-12 flex-1 cursor-pointer flex-col items-center justify-center rounded-xl border bg-zinc-950 leading-tight transition-colors active:scale-[0.98] active:bg-neon-faint",
            pendingNav === "today" ? "border-neon" : "border-zinc-700 hover:border-neon"
          )}
        >
          <span className="flex items-center gap-2 text-sm font-bold text-white">
            {pendingNav === "today" && <Loader2 className="h-4 w-4 animate-spin text-neon" />}
            {weekRangeLabel(weekKeys)}
          </span>
          <span className="text-[10px] font-medium uppercase tracking-widest text-neon">
            Torna a oggi
          </span>
        </button>
        <button
          onClick={() => navigateTo(shiftWeek(1), "next")}
          aria-label="Settimana successiva"
          className={cn(
            "flex h-12 w-14 shrink-0 cursor-pointer items-center justify-center rounded-xl border bg-zinc-950 transition-colors active:scale-95 active:bg-neon-faint",
            pendingNav === "next"
              ? "border-neon text-neon"
              : "border-zinc-700 text-zinc-200 hover:border-neon hover:text-neon"
          )}
        >
          {pendingNav === "next" ? (
            <Loader2 className="h-6 w-6 animate-spin" />
          ) : (
            <ChevronRight className="h-6 w-6" />
          )}
        </button>
      </div>

      {/* Striscia settimanale */}
      <div className="grid grid-cols-7 gap-1.5">
        {weekKeys.map((key) => {
          const d = fromDateKey(key);
          const open = isWorkingDay(key);
          const selected = key === dateKey;
          const count = countByDay.get(key) ?? 0;
          const dayPending = pendingNav === `day-${key}`;
          return (
            <button
              key={key}
              disabled={!open}
              onClick={() => navigateTo(key, `day-${key}`)}
              className={cn(
                "flex cursor-pointer flex-col items-center rounded-xl border py-2 transition-colors active:scale-95",
                selected || dayPending
                  ? "border-neon bg-neon-faint text-neon"
                  : open
                    ? "border-zinc-800 text-zinc-300 hover:border-zinc-600"
                    : "cursor-default border-zinc-900 text-zinc-700",
                key === today && !selected && !dayPending && "border-zinc-500"
              )}
            >
              <span className="text-[10px] font-medium uppercase">
                {DAY_NAMES_IT[d.getDay()].slice(0, 3)}
              </span>
              <span className="text-base font-bold">{d.getDate()}</span>
              {dayPending ? (
                <Loader2 className="mt-0.5 h-1.5 w-1.5 animate-spin text-neon" />
              ) : (
                <span
                  className={cn(
                    "mt-0.5 h-1.5 w-1.5 rounded-full",
                    count > 0 ? "bg-neon" : "bg-transparent"
                  )}
                />
              )}
            </button>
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

      {workingDay && hasCustomSchedule && (
        <ResetScheduleBar dateKey={dateKey} onDone={() => router.refresh()} />
      )}

      {/* Turni del giorno (con velo di caricamento durante la navigazione) */}
      <div className="relative">
        {isPending && (
          <div className="absolute inset-x-0 top-10 z-10 flex justify-center">
            <span className="flex items-center gap-2 rounded-full border border-neon/40 bg-black/90 px-4 py-2 text-xs font-semibold text-neon shadow-lg">
              <Loader2 className="h-4 w-4 animate-spin" />
              Caricamento…
            </span>
          </div>
        )}
        <div
          className={cn(
            "transition-opacity duration-200",
            isPending && "pointer-events-none opacity-40"
          )}
        >
      {!workingDay ? (
        <div className="flex flex-col items-center gap-3 rounded-2xl border border-zinc-800 bg-zinc-950/60 py-14 text-center">
          <CalendarX2 className="h-10 w-10 text-zinc-600" />
          <p className="font-semibold text-zinc-300">Studio chiuso</p>
          <p className="max-w-xs text-sm text-zinc-500">
            Sabato, domenica e festivi non sono prenotabili. Apertura: Lun-Ven
            08:00-13:00 / 15:30-21:30.
          </p>
        </div>
      ) : (
        <div className="space-y-1.5">
          {slotStarts.map((start, i) => {
            const appointment = appointmentAt(start);
            const pauseBefore = i > 0 && start - slotStarts[i - 1] > SLOT_DURATION;
            const turno = i + 1;

            return (
              <div key={start}>
                {pauseBefore && (
                  <div className="my-3 flex items-center gap-3 text-[11px] uppercase tracking-widest text-zinc-600">
                    <div className="h-px flex-1 bg-zinc-900" />
                    Pausa {minutesToLabel(slotStarts[i - 1] + SLOT_DURATION)} -{" "}
                    {minutesToLabel(start)}
                    <div className="h-px flex-1 bg-zinc-900" />
                  </div>
                )}

                {appointment ? (
                  <div className="flex items-center gap-3 rounded-xl border border-neon/40 bg-neon-faint px-4 py-3">
                    <div className="w-16 shrink-0 leading-tight">
                      <p className="text-[10px] font-semibold uppercase tracking-wider text-neon/70">
                        Turno {turno}
                      </p>
                      <p className="text-sm font-bold text-neon">
                        {minutesToLabel(start)}
                      </p>
                    </div>
                    <div className="min-w-0 flex-1">
                      <Link
                        href={`/clients/${appointment.clientId}`}
                        className="block truncate font-semibold text-white hover:text-neon"
                      >
                        {appointment.clientName}
                      </Link>
                      <p className="flex items-center gap-1 text-xs text-zinc-400">
                        <Clock className="h-3 w-3" />
                        {minutesToLabel(appointment.startMin)} -{" "}
                        {minutesToLabel(appointment.startMin + appointment.durationMin)}
                        {appointment.notes && ` · ${appointment.notes}`}
                      </p>
                    </div>
                    <button
                      onClick={() => setEditTurnoIndex(i)}
                      aria-label={`Modifica orario turno ${turno}`}
                      className="cursor-pointer rounded-lg p-2 text-zinc-500 transition-colors hover:bg-zinc-900 hover:text-neon"
                    >
                      <Pencil className="h-4 w-4" />
                    </button>
                    <form
                      action={deleteAppointment}
                      onSubmit={(e) => {
                        if (!confirm("Eliminare questo appuntamento?")) e.preventDefault();
                      }}
                    >
                      <input type="hidden" name="id" value={appointment.id} />
                      <button
                        type="submit"
                        aria-label="Elimina appuntamento"
                        className="cursor-pointer rounded-lg p-2 text-zinc-500 transition-colors hover:bg-red-950/50 hover:text-red-400"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </form>
                  </div>
                ) : (
                  <div className="flex items-stretch gap-1.5">
                    <button
                      onClick={() => openNewAppointment(start)}
                      className="group flex min-w-0 flex-1 cursor-pointer items-center gap-3 rounded-xl border border-dashed border-zinc-800 px-4 py-3 text-left transition-colors hover:border-neon/60 hover:bg-neon-faint"
                    >
                      <div className="w-16 shrink-0 leading-tight">
                        <p className="text-[10px] font-semibold uppercase tracking-wider text-zinc-600 group-hover:text-neon/70">
                          Turno {turno}
                        </p>
                        <p className="text-sm font-medium text-zinc-500 group-hover:text-neon">
                          {minutesToLabel(start)}
                        </p>
                      </div>
                      <span className="truncate text-sm text-zinc-600 group-hover:text-zinc-300">
                        {minutesToLabel(start)} - {minutesToLabel(start + SLOT_DURATION)} ·
                        Libero
                      </span>
                      <Plus className="ml-auto h-4 w-4 shrink-0 text-zinc-700 group-hover:text-neon" />
                    </button>
                    <button
                      onClick={() => setEditTurnoIndex(i)}
                      aria-label={`Modifica orario turno ${turno}`}
                      className="flex w-11 shrink-0 cursor-pointer items-center justify-center rounded-xl border border-zinc-800 text-zinc-600 transition-colors hover:border-neon/60 hover:text-neon"
                    >
                      <Pencil className="h-4 w-4" />
                    </button>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
        </div>
      </div>

      <NewAppointmentDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        dateKey={dateKey}
        slotStarts={slotStarts}
        clients={clients}
        dayAppointments={dayAppointments}
        preselectedStart={preselectedStart}
        onCreated={() => {
          setDialogOpen(false);
          router.refresh();
        }}
      />

      <EditTurnoDialog
        open={editTurnoIndex !== null}
        onOpenChange={(o) => !o && setEditTurnoIndex(null)}
        dateKey={dateKey}
        slotStarts={slotStarts}
        dayAppointments={dayAppointments}
        turnoIndex={editTurnoIndex ?? 0}
        onSaved={() => {
          setEditTurnoIndex(null);
          router.refresh();
        }}
      />
    </div>
  );
}

function ResetScheduleBar({
  dateKey,
  onDone,
}: {
  dateKey: string;
  onDone: () => void;
}) {
  const [state, formAction, pending] = useActionState(resetDaySchedule, {});

  useEffect(() => {
    if (state.ok) onDone();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [state]);

  return (
    <form
      action={formAction}
      onSubmit={(e) => {
        if (!confirm("Ripristinare gli orari standard per questo giorno?"))
          e.preventDefault();
      }}
      className="flex items-center justify-between gap-3 rounded-xl border border-amber-700/40 bg-amber-950/20 px-4 py-2.5"
    >
      <input type="hidden" name="date" value={dateKey} />
      <p className="text-xs font-medium text-amber-400">
        Questo giorno ha orari personalizzati
      </p>
      <button
        type="submit"
        disabled={pending}
        className="flex shrink-0 cursor-pointer items-center gap-1.5 rounded-lg border border-amber-700/50 px-3 py-1.5 text-xs font-semibold text-amber-300 transition-colors hover:bg-amber-900/30 disabled:opacity-50"
      >
        {pending ? (
          <Loader2 className="h-3.5 w-3.5 animate-spin" />
        ) : (
          <RotateCcw className="h-3.5 w-3.5" />
        )}
        Ripristina standard
      </button>
    </form>
  );
}

function EditTurnoDialog({
  open,
  onOpenChange,
  dateKey,
  slotStarts,
  dayAppointments,
  turnoIndex,
  onSaved,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  dateKey: string;
  slotStarts: number[];
  dayAppointments: Appointment[];
  turnoIndex: number;
  onSaved: () => void;
}) {
  const [state, formAction, pending] = useActionState(updateDaySchedule, {});
  const currentStart = slotStarts[turnoIndex] ?? 0;
  const followingCount = slotStarts.length - turnoIndex - 1;

  // Orario scelto, regolato a passi di 15 minuti coi pulsanti − / +
  const [value, setValue] = useState(currentStart);
  useEffect(() => {
    if (open) setValue(currentStart);
  }, [open, currentStart]);

  const bookedStarts = useMemo(
    () => new Set(dayAppointments.map((a) => a.startMin)),
    [dayAppointments]
  );

  // Limite minimo: la fine del turno OCCUPATO precedente più vicino (i turni
  // vuoti in mezzo si possono "scavalcare": verranno eliminati), o le 05:00.
  // Limite massimo: l'ultimo turno deve finire entro mezzanotte.
  const minStart = useMemo(() => {
    for (let j = turnoIndex - 1; j >= 0; j--) {
      if (bookedStarts.has(slotStarts[j])) return slotStarts[j] + SLOT_DURATION;
    }
    return 5 * 60;
  }, [turnoIndex, slotStarts, bookedStarts]);
  const maxStart = 24 * 60 - SLOT_DURATION * (slotStarts.length - turnoIndex);

  // Anteprima del nuovo layout con la stessa logica usata dal server:
  // da qui si ricavano i turni vuoti eliminati e i nuovi turni creati
  const preview = useMemo(() => {
    if (value === currentStart) return null;
    const result = shiftDaySchedule(slotStarts, turnoIndex, value, bookedStarts);
    return "error" in result ? null : result;
  }, [value, currentStart, slotStarts, turnoIndex, bookedStarts]);

  const removedTurni = useMemo(() => {
    if (!preview) return [];
    return slotStarts
      .map((start, j) => ({ turno: j + 1, start }))
      .filter(({ start }) => !(start in preview.moves));
  }, [preview, slotStarts]);

  const addedStarts = useMemo(() => {
    if (!preview) return [];
    const movedTo = new Set(Object.values(preview.moves));
    return preview.starts.filter((s) => !movedTo.has(s));
  }, [preview]);

  const step = (delta: number) =>
    setValue((v) => Math.min(maxStart, Math.max(minStart, v + delta)));

  useEffect(() => {
    if (state.ok) onSaved();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [state]);

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Modifica orario · Turno {turnoIndex + 1}</DialogTitle>
          <DialogDescription>
            {formatDateIt(dateKey)} — vale solo per questo giorno
          </DialogDescription>
        </DialogHeader>
        <form action={formAction} className="space-y-4" key={`${dateKey}-${turnoIndex}`}>
          <input type="hidden" name="date" value={dateKey} />
          <input type="hidden" name="turnoIndex" value={turnoIndex} />
          <input type="hidden" name="newStart" value={minutesToLabel(value)} />

          <div className="space-y-2">
            <Label>Nuovo orario di inizio</Label>
            <div className="flex items-center justify-between gap-3 rounded-2xl border border-zinc-800 bg-zinc-950 p-3">
              <button
                type="button"
                onClick={() => step(-15)}
                disabled={value - 15 < minStart}
                aria-label="15 minuti prima"
                className="flex h-14 w-16 shrink-0 cursor-pointer flex-col items-center justify-center rounded-xl border border-zinc-700 text-zinc-200 transition-colors hover:border-neon hover:text-neon active:scale-95 active:bg-neon-faint disabled:cursor-default disabled:opacity-30 disabled:hover:border-zinc-700 disabled:hover:text-zinc-200"
              >
                <span className="text-lg font-bold leading-none">−15</span>
                <span className="mt-0.5 text-[9px] uppercase tracking-wider text-zinc-500">
                  min
                </span>
              </button>
              <div className="min-w-0 text-center leading-tight">
                <p className="text-3xl font-extrabold tabular-nums text-neon">
                  {minutesToLabel(value)}
                </p>
                <p className="mt-0.5 text-xs text-zinc-500">
                  fine {minutesToLabel(value + SLOT_DURATION)}
                  {value !== currentStart && (
                    <span className="text-zinc-400">
                      {" "}
                      · era {minutesToLabel(currentStart)}
                    </span>
                  )}
                </p>
              </div>
              <button
                type="button"
                onClick={() => step(15)}
                disabled={value + 15 > maxStart}
                aria-label="15 minuti dopo"
                className="flex h-14 w-16 shrink-0 cursor-pointer flex-col items-center justify-center rounded-xl border border-zinc-700 text-zinc-200 transition-colors hover:border-neon hover:text-neon active:scale-95 active:bg-neon-faint disabled:cursor-default disabled:opacity-30 disabled:hover:border-zinc-700 disabled:hover:text-zinc-200"
              >
                <span className="text-lg font-bold leading-none">+15</span>
                <span className="mt-0.5 text-[9px] uppercase tracking-wider text-zinc-500">
                  min
                </span>
              </button>
            </div>
            <p className="text-xs text-zinc-500">
              {followingCount > 0
                ? followingCount === 1
                  ? "Il turno successivo si adegua automaticamente, e gli appuntamenti già fissati si spostano con il proprio turno."
                  : `I ${followingCount} turni successivi si adeguano automaticamente, e gli appuntamenti già fissati si spostano con il proprio turno.`
                : "Gli appuntamenti già fissati su questo turno si spostano con il nuovo orario."}
            </p>
          </div>

          {removedTurni.length > 0 && (
            <p className="rounded-xl border border-amber-700/40 bg-amber-950/20 px-4 py-3 text-sm text-amber-400">
              ⚠️ Anticipando alle {minutesToLabel(value)}{" "}
              {removedTurni.length === 1
                ? `il turno ${removedTurni[0].turno} delle ${minutesToLabel(removedTurni[0].start)} (vuoto) verrà eliminato`
                : `verranno eliminati ${removedTurni.length} turni vuoti (${removedTurni
                    .map((r) => `${r.turno}° delle ${minutesToLabel(r.start)}`)
                    .join(", ")})`}{" "}
              per questo giorno.
            </p>
          )}

          {addedStarts.length > 0 && (
            <p className="rounded-xl border border-neon/30 bg-neon-faint px-4 py-3 text-sm text-neon">
              ✨ Nello spazio liberato{" "}
              {addedStarts.length === 1
                ? `verrà creato un nuovo turno vuoto alle ${minutesToLabel(addedStarts[0])}`
                : `verranno creati ${addedStarts.length} nuovi turni vuoti (${addedStarts
                    .map((s) => minutesToLabel(s))
                    .join(", ")})`}
              .
            </p>
          )}

          {state.error && (
            <p className="rounded-xl border border-red-900/60 bg-red-950/40 px-4 py-3 text-sm text-red-400">
              {state.error}
            </p>
          )}

          <Button
            type="submit"
            className="w-full"
            disabled={pending || value === currentStart}
          >
            {pending
              ? "Salvataggio…"
              : value === currentStart
                ? "Scegli un nuovo orario"
                : `Sposta alle ${minutesToLabel(value)}`}
          </Button>
        </form>
      </DialogContent>
    </Dialog>
  );
}

function NewAppointmentDialog({
  open,
  onOpenChange,
  dateKey,
  slotStarts,
  clients,
  dayAppointments,
  preselectedStart,
  onCreated,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  dateKey: string;
  slotStarts: number[];
  clients: ClientOption[];
  dayAppointments: Appointment[];
  preselectedStart: number | null;
  onCreated: () => void;
}) {
  const [state, formAction, pending] = useActionState(createAppointment, {});

  // Turni liberi del giorno (da 1 ora, senza sovrapposizioni)
  const freeSlots = useMemo(() => {
    return slotStarts
      .map((start, i) => ({ start, turno: i + 1 }))
      .filter(
        ({ start }) =>
          !dayAppointments.some(
            (a) => start < a.startMin + a.durationMin && a.startMin < start + SLOT_DURATION
          )
      );
  }, [slotStarts, dayAppointments]);

  useEffect(() => {
    if (state.ok) onCreated();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [state]);

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Nuovo appuntamento</DialogTitle>
          <DialogDescription>
            {formatDateIt(dateKey)} · turni da 1 ora
          </DialogDescription>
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
              <Label htmlFor="startMin">Turno (1 ora)</Label>
              <Select
                id="startMin"
                name="startMin"
                required
                key={preselectedStart}
                defaultValue={
                  preselectedStart !== null &&
                  freeSlots.some((s) => s.start === preselectedStart)
                    ? String(preselectedStart)
                    : ""
                }
              >
                <option value="" disabled>
                  Seleziona turno…
                </option>
                {freeSlots.map(({ start, turno }) => (
                  <option key={start} value={start}>
                    Turno {turno} · {minutesToLabel(start)} -{" "}
                    {minutesToLabel(start + SLOT_DURATION)}
                  </option>
                ))}
              </Select>
              {freeSlots.length === 0 && (
                <p className="text-xs text-amber-400">
                  Nessun turno libero in questo giorno.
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

            <Button type="submit" className="w-full" disabled={pending || freeSlots.length === 0}>
              {pending ? "Salvataggio…" : "Salva appuntamento"}
            </Button>
          </form>
        )}
      </DialogContent>
    </Dialog>
  );
}
