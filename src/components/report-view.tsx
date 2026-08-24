"use client";

import Image from "next/image";
import Link from "next/link";
import { ArrowLeft, Printer } from "lucide-react";
import { Instagram } from "@/components/icons";
import {
  minutesToLabel,
  formatDateShortIt,
  formatDateIt,
  fromDateKey,
  DAY_NAMES_IT,
} from "@/lib/schedule";
import { Button } from "@/components/ui/button";
import {
  WeightChart,
  CompositionChart,
  type MeasurementPoint,
} from "@/components/measurement-charts";

type Measurement = MeasurementPoint & { id: number };

type PastAppointment = {
  id: number;
  date: string;
  startMin: number;
  durationMin: number;
};

export function ReportView({
  client,
  measurements,
  pastAppointments,
  today,
}: {
  client: { id: number; firstName: string; lastName: string; phone: string };
  measurements: Measurement[];
  pastAppointments: PastAppointment[];
  today: string;
}) {
  const first = measurements[0];
  const latest = measurements.at(-1);
  const totalMinutes = pastAppointments.reduce((sum, a) => sum + a.durationMin, 0);

  return (
    <div>
      {/* Barra azioni (non stampata) */}
      <div className="no-print mb-5 flex items-center justify-between">
        <Link
          href={`/clients/${client.id}`}
          className="inline-flex items-center gap-2 rounded-xl px-3 py-2 text-sm text-zinc-400 transition-colors hover:bg-zinc-900 hover:text-neon"
        >
          <ArrowLeft className="h-4 w-4" />
          Torna al cliente
        </Link>
        <Button onClick={() => window.print()}>
          <Printer className="h-4 w-4" />
          Stampa / Salva PDF
        </Button>
      </div>

      {/* Documento report: sfondo bianco anche a schermo per anteprima fedele */}
      <div className="print-page rounded-2xl bg-white p-6 text-black shadow-2xl sm:p-10 print:rounded-none print:p-0 print:shadow-none">
        {/* Intestazione */}
        <header className="flex items-center justify-between gap-4 border-b-2 border-black pb-5">
          <div className="flex items-center gap-4">
            <div className="relative h-16 w-16 shrink-0 overflow-hidden rounded-xl">
              <Image
                src="/logo.png"
                alt="Logo Mattia Amitrano"
                fill
                sizes="64px"
                className="object-cover"
              />
            </div>
            <div>
              <p className="text-xl font-extrabold leading-tight tracking-tight">
                MATTIA AMITRANO
              </p>
              <p className="text-xs uppercase tracking-[0.3em] text-neutral-600">
                Personal Trainer
              </p>
              <p className="mt-0.5 flex items-center gap-1 text-xs text-neutral-500">
                <Instagram className="h-3 w-3" />
                @pt_mattia_amitrano
              </p>
            </div>
          </div>
          <div className="text-right text-xs text-neutral-500">
            <p>Report del</p>
            <p className="font-semibold text-black">{formatDateShortIt(today)}</p>
          </div>
        </header>

        {/* Cliente */}
        <section className="mt-6">
          <p className="text-xs uppercase tracking-widest text-neutral-500">
            Scheda cliente
          </p>
          <h1 className="text-2xl font-extrabold">
            {client.firstName} {client.lastName}
          </h1>
          {client.phone && (
            <p className="text-sm text-neutral-600">Tel: {client.phone}</p>
          )}
        </section>

        {/* Riepilogo */}
        <section className="mt-6 grid grid-cols-2 gap-3 sm:grid-cols-4">
          <SummaryBox label="Allenamenti svolti" value={String(pastAppointments.length)} />
          <SummaryBox
            label="Ore di allenamento"
            value={`${(totalMinutes / 60).toFixed(1)} h`}
          />
          <SummaryBox
            label="Peso attuale"
            value={latest ? `${latest.weightKg} kg` : "—"}
            sub={
              latest && first && measurements.length > 1
                ? `${latest.weightKg - first.weightKg > 0 ? "+" : ""}${(
                    latest.weightKg - first.weightKg
                  ).toFixed(1)} kg dall'inizio`
                : undefined
            }
          />
          <SummaryBox
            label="Massa grassa"
            value={latest ? `${latest.fatMassPct}%` : "—"}
            sub={
              latest && first && measurements.length > 1
                ? `${latest.fatMassPct - first.fatMassPct > 0 ? "+" : ""}${(
                    latest.fatMassPct - first.fatMassPct
                  ).toFixed(1)}% dall'inizio`
                : undefined
            }
          />
        </section>

        {/* Andamento parametri */}
        <section className="mt-8">
          <h2 className="mb-3 border-b border-neutral-300 pb-1 text-lg font-bold">
            Andamento parametri fisici
          </h2>
          {measurements.length === 0 ? (
            <p className="text-sm text-neutral-500">
              Nessuna misurazione registrata.
            </p>
          ) : (
            <>
              <p className="mb-1 text-sm font-semibold">Peso (kg)</p>
              <WeightChart measurements={measurements} print />
              <p className="mb-1 mt-5 text-sm font-semibold">
                Composizione corporea (%)
              </p>
              <CompositionChart measurements={measurements} print />

              <table className="mt-5 w-full border-collapse text-sm">
                <thead>
                  <tr className="border-b-2 border-black text-left text-xs uppercase tracking-wider">
                    <th className="py-2 pr-3">Data</th>
                    <th className="py-2 pr-3">Peso (kg)</th>
                    <th className="py-2 pr-3">Massa magra (%)</th>
                    <th className="py-2 pr-3">Massa grassa (%)</th>
                    <th className="py-2">Acqua (%)</th>
                  </tr>
                </thead>
                <tbody>
                  {measurements.map((m) => (
                    <tr key={m.id} className="border-b border-neutral-300">
                      <td className="py-1.5 pr-3 font-medium">
                        {formatDateShortIt(m.date)}
                      </td>
                      <td className="py-1.5 pr-3">{m.weightKg}</td>
                      <td className="py-1.5 pr-3">{m.leanMassPct}</td>
                      <td className="py-1.5 pr-3">{m.fatMassPct}</td>
                      <td className="py-1.5">{m.waterPct}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </>
          )}
        </section>

        {/* Storico presenze */}
        <section className="mt-8">
          <h2 className="mb-3 border-b border-neutral-300 pb-1 text-lg font-bold">
            Storico presenze ({pastAppointments.length})
          </h2>
          {pastAppointments.length === 0 ? (
            <p className="text-sm text-neutral-500">
              Nessun allenamento svolto finora.
            </p>
          ) : (
            <div className="columns-1 gap-6 sm:columns-2">
              {pastAppointments.map((a) => {
                const d = fromDateKey(a.date);
                return (
                  <p
                    key={a.id}
                    className="flex justify-between break-inside-avoid border-b border-dotted border-neutral-300 py-1 text-sm"
                  >
                    <span>
                      {DAY_NAMES_IT[d.getDay()].slice(0, 3)}{" "}
                      {formatDateShortIt(a.date)}
                    </span>
                    <span className="text-neutral-600">
                      {minutesToLabel(a.startMin)} -{" "}
                      {minutesToLabel(a.startMin + a.durationMin)}
                    </span>
                  </p>
                );
              })}
            </div>
          )}
        </section>

        {/* Piè di pagina */}
        <footer className="mt-10 border-t border-neutral-300 pt-4 text-center text-xs text-neutral-500">
          <p>
            Mattia Amitrano · Personal Trainer · Instagram: @pt_mattia_amitrano
          </p>
          <p className="mt-0.5">Report generato il {formatDateIt(today)}</p>
        </footer>
      </div>
    </div>
  );
}

function SummaryBox({
  label,
  value,
  sub,
}: {
  label: string;
  value: string;
  sub?: string;
}) {
  return (
    <div className="rounded-xl border border-neutral-300 px-4 py-3">
      <p className="text-[10px] uppercase tracking-wider text-neutral-500">{label}</p>
      <p className="text-lg font-extrabold">{value}</p>
      {sub && <p className="text-xs text-neutral-500">{sub}</p>}
    </div>
  );
}
