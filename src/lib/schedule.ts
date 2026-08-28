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

/** True se startMin coincide con l'inizio di un turno valido da 1 ora */
export function isValidSlotStart(startMin: number): boolean {
  return allSlotStarts().includes(startMin);
}

/** Numero del turno (1-based) per un orario di inizio, o null se non valido */
export function slotNumber(startMin: number): number | null {
  const idx = allSlotStarts().indexOf(startMin);
  return idx === -1 ? null : idx + 1;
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
