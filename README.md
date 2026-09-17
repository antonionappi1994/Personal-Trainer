# Mattia Amitrano · Personal Trainer — Gestionale

Applicazione web gestionale per Personal Trainer, ottimizzata **Mobile-First** (esperienza da app nativa su smartphone, pienamente utilizzabile su desktop).

![Tema](https://img.shields.io/badge/tema-dark%20%23000000-black) ![Accento](https://img.shields.io/badge/accento-%2300FF00-00ff00)

## Funzionalità

- 🔐 **Login con Master Password** — utenza unica preimpostata per Mattia Amitrano, nessuna registrazione pubblica
- 📅 **Calendario appuntamenti** — vista giornaliera con striscia settimanale, turni fissi da 1 ora (Turno 1: 08:00-09:00, ecc.), apertura Lun-Ven 08:00-13:00 / 15:30-21:30, weekend e festivi italiani bloccati automaticamente (Pasquetta inclusa), controllo sovrapposizioni
- 👥 **Rubrica clienti (CRM)** — anagrafica con nome, cognome, telefono e note; ricerca rapida
- 📈 **Tracking parametri fisici** — peso, massa magra, massa grassa, acqua corporea con data di misurazione; grafici a linee in verde neon per visualizzare i progressi
- 🖨️ **Report stampabile** — scheda cliente con logo, storico presenze e andamento parametri, ottimizzata per stampa/PDF (sfondo bianco, testo nero via `@media print`)
- 📷 **Link Instagram** sempre presente: [@pt_mattia_amitrano](https://www.instagram.com/pt_mattia_amitrano)

## 🦟 Mosquito Invasion (mini-gioco)

Browser game mobile in stile *survivors* incluso nel progetto, raggiungibile su **`/mosquito-invasion`** senza login (o aprendo direttamente `public/mosquito-invasion/index.html`).

- Sopravvivi a ondate crescenti di zanzare: comune, tigre, sciame, zanzarone, anofele e la **Zanzara Regina** (boss ogni 3 minuti)
- 7 armi automatiche (paletta, spray, zampirone, racchetta elettrica, candela alla citronella, zanzariera, ultrasuoni) e 8 potenziamenti passivi, ciascuno con 5 livelli
- Raccogli le gemme di esperienza per salire di livello e scegliere tra 3 potenziamenti
- Controlli: joystick virtuale (tocca e trascina) su mobile, WASD/frecce su desktop, `P`/`Esc` per la pausa
- Record salvato in locale, installabile come web app (manifest PWA)
- Nessuna dipendenza: canvas 2D e DOM in `public/mosquito-invasion/`

## Stack

- **Next.js 15** (App Router, Server Actions, Turbopack)
- **Tailwind CSS 4** — dark mode nativa (nero `#000000`, bianco, verde neon `#00FF00`)
- **Componenti UI** in stile shadcn/ui (Radix Dialog, cva, lucide-react)
- **Prisma ORM + SQLite** — zero configurazione, database in un file
- **Recharts** — grafici andamento parametri
- **jose + bcryptjs** — sessione JWT in cookie httpOnly

## Avvio rapido

```bash
# 1. Installa le dipendenze
npm install

# 2. Configura le variabili d'ambiente
cp .env.example .env
# Modifica MASTER_PASSWORD e SESSION_SECRET in .env

# 3. Crea il database e l'utenza admin
npm run db:setup

# 4. Avvia in sviluppo
npm run dev
```

Apri [http://localhost:3000](http://localhost:3000) ed effettua l'accesso con la `MASTER_PASSWORD` configurata (default: `mattia2024` — **cambiarla in produzione**).

### Build di produzione

```bash
npm run build
npm start
```

## Struttura

```
prisma/
  schema.prisma      # Admin, Client, Appointment, Measurement
  seed.ts            # crea l'utenza "Mattia Amitrano"
src/
  middleware.ts      # protezione rotte via JWT
  lib/
    auth.ts          # sessione (jose)
    schedule.ts      # orari di apertura, slot, festività italiane
    prisma.ts        # client Prisma singleton
  app/
    actions.ts       # Server Actions (login, clienti, appuntamenti, misurazioni)
    login/           # schermata di accesso
    (app)/           # area autenticata
      page.tsx       # calendario
      clients/       # rubrica, dettaglio cliente, report stampabile
  components/        # UI (stile shadcn) + viste calendario/cliente/report
public/logo.png      # logo Mattia Amitrano
```

## Note operative

- La password di accesso si cambia impostando `MASTER_PASSWORD` in `.env` e rieseguendo `npx prisma db seed`.
- Il database SQLite è in `prisma/dev.db` (escluso dal versionamento): per il backup basta copiare il file.

## Deploy in produzione (Vercel + Turso)

L'app è pronta per Vercel con database [Turso](https://turso.tech) (libSQL):

1. **Turso**: crea un database e recupera `TURSO_DATABASE_URL` (es. `libsql://nome-db-org.turso.io`) e `TURSO_AUTH_TOKEN`.
2. **Inizializza il database** (migrazioni + utenza admin):
   ```bash
   TURSO_DATABASE_URL="libsql://..." TURSO_AUTH_TOKEN="..." \
   MASTER_PASSWORD="la-tua-password" npm run db:setup:prod
   ```
3. **Vercel**: importa il repository GitHub e imposta le variabili d'ambiente:
   - `TURSO_DATABASE_URL`
   - `TURSO_AUTH_TOKEN`
   - `SESSION_SECRET` (stringa lunga e casuale)
4. Deploy: Vercel esegue `npm run build` (webpack; `prisma generate` gira nel `postinstall`).

Con le variabili `TURSO_*` assenti l'app usa il file SQLite locale (`DATABASE_URL`), quindi lo sviluppo in locale resta invariato.
