// Logica di apertura dello studio:
// Lun-Ven, 08:00-13:00 e 15:30-21:30, turni fissi da 1 ora.

export const SLOT_DURATION = 60;

// Finestre di apertura in minuti da mezzanotte
export const OPENING_WINDOWS: { start: number; end: number }[] = [
  { start: 8 * 60, end: 13 * 60 }, // 08:00 - 13:00
  { start: 15 * 60 + 30, end: 21 * 60 + 30 }, // 15:30 - 21:30
];

export function minutesToLabel(min: number): string {
  const h = Math.floor(min / 60);
  const m = min % 60;
  return `${String(h).padStart(2, "0")}:${String(m).padStart(2, "0")}`;
}

/** Orari di inizio dei turni da 1 ora (es. 08:00, 09:00, …, 15:30, 16:30, …) */
export function allSlotStarts(): number[] {
  const starts: number[] = [];
  for (const w of OPENING_WINDOWS) {
    for (let t = w.start; t + SLOT_DURATION <= w.end; t += SLOT_DURATION) {
      starts.push(t);
    }
  }
  return starts;
}

/** Layout dei turni di un giorno: override personalizzato oppure quello standard */
export function slotStartsForDay(override?: number[] | null): number[] {
  return override && override.length > 0 ? override : allSlotStarts();
}

/** Deserializza gli orari personalizzati salvati come JSON, con controllo di validità */
export function parseStartsJson(json: string | null | undefined): number[] | null {
  if (!json) return null;
  try {
    const arr = JSON.parse(json);
    if (
      Array.isArray(arr) &&
      arr.length > 0 &&
      arr.every((n) => Number.isInteger(n) && n >= 0 && n < 24 * 60)
    ) {
      return arr as number[];
    }
  } catch {
    // JSON corrotto: si ricade sugli orari standard
  }
  return null;
}

/**
 * Ricalcola il layout del giorno spostando l'inizio del turno `index` a `newStart`.
 *
 * Posticipo: i turni successivi si adeguano (quelli contigui restano incollati
 * al precedente, quelli dopo una pausa mantengono l'orario salvo sovrapposizioni).
 * Anticipo: i turni precedenti VUOTI che verrebbero sovrapposti vengono eliminati
 * dal giorno; un turno precedente occupato invece blocca l'anticipo.
 *
 * Oltre al nuovo layout restituisce `moves`: mappa vecchio orario → nuovo orario
 * dei turni sopravvissuti, usata per spostare gli appuntamenti col proprio turno.
 */
export function shiftDaySchedule(
  currentStarts: number[],
  index: number,
  newStart: number,
  bookedStarts: ReadonlySet<number> = new Set()
): { starts: number[]; moves: Record<number, number> } | { error: string } {
  if (index < 0 || index >= currentStarts.length) return { error: "Turno non valido" };
  if (newStart % 15 !== 0) return { error: "L'orario deve essere a passi di 15 minuti" };
  if (newStart < 0) return { error: "Orario non valido" };

  // Predecessori: quelli che finiscono entro il nuovo orario restano,
  // quelli sovrapposti vengono eliminati se vuoti (errore se occupati)
  const kept: number[] = [];
  for (let j = 0; j < index; j++) {
    const start = currentStarts[j];
    if (start + SLOT_DURATION <= newStart) {
      kept.push(start);
    } else if (bookedStarts.has(start)) {
      return {
        error: `Il turno ${j + 1} delle ${minutesToLabel(start)} è occupato: non può essere eliminato. Sposta o cancella prima quell'appuntamento.`,
      };
    }
    // sovrapposto ma vuoto: eliminato
  }

  const moves: Record<number, number> = {};
  for (const start of kept) moves[start] = start;
  const oldStart = currentStarts[index];
  moves[oldStart] = newStart;

  const starts = [...kept, newStart];
  for (let i = index + 1; i < currentStarts.length; i++) {
    const wasContiguous = currentStarts[i] - currentStarts[i - 1] === SLOT_DURATION;
    const prevNew = starts[starts.length - 1];
    const next = wasContiguous
      ? prevNew + SLOT_DURATION
      : Math.max(currentStarts[i], prevNew + SLOT_DURATION);
    moves[currentStarts[i]] = next;
    starts.push(next);
  }

  // Passata finale su tutta la giornata: nessun buco di almeno 60 minuti
  // deve sopravvivere a una modifica — viene riempito con nuovi turni vuoti.
  // Unica eccezione: la pausa pranzo (il varco che nel layout precedente era
  // già una pausa e coincide con la finestra standard 13:00-15:30), che viene
  // conservata; se però è cresciuta con lo spostamento, l'eccesso viene
  // riempito dal lato del turno spostato.
  const pauseWindowStart = OPENING_WINDOWS[0].end; // 13:00
  const pauseWindowEnd = OPENING_WINDOWS[1]?.start ?? OPENING_WINDOWS[0].end; // 15:30

  const oldPosOf: Record<number, number> = {};
  for (const [oldPos, newPos] of Object.entries(moves)) {
    oldPosOf[newPos] = Number(oldPos);
  }

  const inserted: number[] = [];
  for (let i = 1; i < starts.length; i++) {
    const a = starts[i - 1];
    const b = starts[i];
    const gap = b - (a + SLOT_DURATION);
    if (gap < SLOT_DURATION) continue;

    const oldA = oldPosOf[a];
    const oldB = oldPosOf[b];
    const oldGap = oldB - (oldA + SLOT_DURATION);
    const isLunchPause =
      oldGap >= SLOT_DURATION &&
      oldA + SLOT_DURATION < pauseWindowEnd &&
      oldB > pauseWindowStart;

    if (!isLunchPause) {
      // Buco anomalo: riempito per intero, dall'inizio del varco
      for (let t = a + SLOT_DURATION; t + SLOT_DURATION <= b; t += SLOT_DURATION) {
        inserted.push(t);
      }
    } else if (gap > oldGap) {
      // Pausa pranzo cresciuta: si riempie solo l'eccesso, dal lato del
      // turno che si è spostato
      const count = Math.floor((gap - oldGap) / SLOT_DURATION);
      const bMovedLater = b > oldB;
      for (let k = 1; k <= count; k++) {
        inserted.push(
          bMovedLater ? b - SLOT_DURATION * k : a + SLOT_DURATION * k
        );
      }
    }
  }
  const finalStarts = [...starts, ...inserted].sort((a, b) => a - b);

  const lastEnd = finalStarts[finalStarts.length - 1] + SLOT_DURATION;
  if (lastEnd > 24 * 60)
    return { error: "Con questo orario l'ultimo turno finirebbe dopo mezzanotte" };

  return { starts: finalStarts, moves };
}

/** Converte "HH:MM" in minuti da mezzanotte, o null se non valido */
export function timeStringToMinutes(value: string): number | null {
  const m = /^(\d{1,2}):(\d{2})$/.exec(value.trim());
  if (!m) return null;
  const h = Number(m[1]);
  const min = Number(m[2]);
  if (h < 0 || h > 23 || min < 0 || min > 59) return null;
  return h * 60 + min;
}

/** Calcolo della Pasqua (algoritmo di Gauss) — restituisce { month (1-12), day } */
function easterDate(year: number): { month: number; day: number } {
  const a = year % 19;
  const b = Math.floor(year / 100);
  const c = year % 100;
  const d = Math.floor(b / 4);
  const e = b % 4;
  const f = Math.floor((b + 8) / 25);
  const g = Math.floor((b - f + 1) / 3);
  const h = (19 * a + b - d - g + 15) % 30;
  const i = Math.floor(c / 4);
  const k = c % 4;
  const l = (32 + 2 * e + 2 * i - h - k) % 7;
  const m = Math.floor((a + 11 * h + 22 * l) / 451);
  const month = Math.floor((h + l - 7 * m + 114) / 31);
  const day = ((h + l - 7 * m + 114) % 31) + 1;
  return { month, day };
}

/** Festività nazionali italiane ("rossi di calendario") per un anno, come "YYYY-MM-DD" */
export function italianHolidays(year: number): Set<string> {
  const pad = (n: number) => String(n).padStart(2, "0");
  const fixed = [
    [1, 1], // Capodanno
    [1, 6], // Epifania
    [4, 25], // Liberazione
    [5, 1], // Festa del Lavoro
    [6, 2], // Festa della Repubblica
    [8, 15], // Ferragosto
    [11, 1], // Ognissanti
    [12, 8], // Immacolata
    [12, 25], // Natale
    [12, 26], // Santo Stefano
  ];
  const set = new Set(fixed.map(([m, d]) => `${year}-${pad(m)}-${pad(d)}`));
  // Pasquetta (lunedì dell'Angelo) = Pasqua + 1 giorno
  const easter = easterDate(year);
  const easterMonday = new Date(Date.UTC(year, easter.month - 1, easter.day + 1));
  set.add(
    `${easterMonday.getUTCFullYear()}-${pad(easterMonday.getUTCMonth() + 1)}-${pad(
      easterMonday.getUTCDate()
    )}`
  );
  return set;
}

export function toDateKey(d: Date): string {
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function fromDateKey(key: string): Date {
  const [y, m, d] = key.split("-").map(Number);
  return new Date(y, m - 1, d);
}

/** True se il giorno è lavorativo: Lun-Ven e non festivo */
export function isWorkingDay(dateKey: string): boolean {
  const d = fromDateKey(dateKey);
  const dow = d.getDay(); // 0 = domenica, 6 = sabato
  if (dow === 0 || dow === 6) return false;
  if (italianHolidays(d.getFullYear()).has(dateKey)) return false;
  return true;
}

export const DAY_NAMES_IT = [
  "Domenica",
  "Lunedì",
  "Martedì",
  "Mercoledì",
  "Giovedì",
  "Venerdì",
  "Sabato",
];

export const MONTH_NAMES_IT = [
  "Gennaio",
  "Febbraio",
  "Marzo",
  "Aprile",
  "Maggio",
  "Giugno",
  "Luglio",
  "Agosto",
  "Settembre",
  "Ottobre",
  "Novembre",
  "Dicembre",
];

export function formatDateIt(dateKey: string): string {
  const d = fromDateKey(dateKey);
  return `${DAY_NAMES_IT[d.getDay()]} ${d.getDate()} ${MONTH_NAMES_IT[d.getMonth()]} ${d.getFullYear()}`;
}

export function formatDateShortIt(dateKey: string): string {
  const d = fromDateKey(dateKey);
  return `${String(d.getDate()).padStart(2, "0")}/${String(d.getMonth() + 1).padStart(2, "0")}/${d.getFullYear()}`;
}
