"use client";

import { useMemo, useState, useActionState } from "react";
import Link from "next/link";
import { Plus, Search, Phone, ChevronRight, Users } from "lucide-react";
import { createClient } from "@/app/actions";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogDescription,
} from "@/components/ui/dialog";

type ClientRow = {
  id: number;
  firstName: string;
  lastName: string;
  phone: string;
  appointmentsCount: number;
  measurementsCount: number;
};

export function ClientsList({ clients }: { clients: ClientRow[] }) {
  const [query, setQuery] = useState("");
  const [dialogOpen, setDialogOpen] = useState(false);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return clients;
    return clients.filter((c) =>
      `${c.firstName} ${c.lastName} ${c.phone}`.toLowerCase().includes(q)
    );
  }, [clients, query]);

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-extrabold tracking-tight">Clienti</h1>
        <Button size="sm" onClick={() => setDialogOpen(true)}>
          <Plus className="h-4 w-4" />
          Nuovo cliente
        </Button>
      </div>

      <div className="relative">
        <Search className="absolute left-4 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-500" />
        <Input
          placeholder="Cerca per nome o telefono…"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          className="pl-11"
        />
      </div>

      {filtered.length === 0 ? (
        <div className="flex flex-col items-center gap-3 rounded-2xl border border-zinc-800 bg-zinc-950/60 py-14 text-center">
          <Users className="h-10 w-10 text-zinc-600" />
          <p className="font-semibold text-zinc-300">
            {clients.length === 0 ? "Nessun cliente in rubrica" : "Nessun risultato"}
          </p>
          {clients.length === 0 && (
            <p className="max-w-xs text-sm text-zinc-500">
              Aggiungi il tuo primo cliente per iniziare a fissare appuntamenti e
              tracciare i progressi.
            </p>
          )}
        </div>
      ) : (
        <ul className="space-y-2">
          {filtered.map((c) => (
            <li key={c.id}>
              <Link
                href={`/clients/${c.id}`}
                className="flex items-center gap-4 rounded-2xl border border-zinc-800 bg-zinc-950/60 px-4 py-3.5 transition-colors hover:border-neon/50"
              >
                <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-neon-faint text-sm font-bold text-neon">
                  {c.firstName[0]}
                  {c.lastName[0]}
                </div>
                <div className="min-w-0 flex-1">
                  <p className="truncate font-semibold">
                    {c.firstName} {c.lastName}
                  </p>
                  <p className="flex items-center gap-3 text-xs text-zinc-500">
                    {c.phone && (
                      <span className="inline-flex items-center gap-1">
                        <Phone className="h-3 w-3" />
                        {c.phone}
                      </span>
                    )}
                    <span>{c.appointmentsCount} appuntamenti</span>
                    <span>{c.measurementsCount} misurazioni</span>
                  </p>
                </div>
                <ChevronRight className="h-5 w-5 shrink-0 text-zinc-600" />
              </Link>
            </li>
          ))}
        </ul>
      )}

      <NewClientDialog open={dialogOpen} onOpenChange={setDialogOpen} />
    </div>
  );
}

function NewClientDialog({
  open,
  onOpenChange,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const [state, formAction, pending] = useActionState(createClient, {});

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Nuovo cliente</DialogTitle>
          <DialogDescription>
            Inserisci i dati anagrafici del cliente.
          </DialogDescription>
        </DialogHeader>
        <form action={formAction} className="space-y-4">
          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-2">
              <Label htmlFor="firstName">Nome *</Label>
              <Input id="firstName" name="firstName" required placeholder="Mario" />
            </div>
            <div className="space-y-2">
              <Label htmlFor="lastName">Cognome *</Label>
              <Input id="lastName" name="lastName" required placeholder="Rossi" />
            </div>
          </div>
          <div className="space-y-2">
            <Label htmlFor="phone">Telefono</Label>
            <Input
              id="phone"
              name="phone"
              type="tel"
              inputMode="tel"
              placeholder="+39 333 1234567"
            />
          </div>
          <div className="space-y-2">
            <Label htmlFor="notes">Note</Label>
            <Textarea
              id="notes"
              name="notes"
              placeholder="Obiettivi, infortuni, preferenze…"
            />
          </div>
          {state.error && (
            <p className="rounded-xl border border-red-900/60 bg-red-950/40 px-4 py-3 text-sm text-red-400">
              {state.error}
            </p>
          )}
          <Button type="submit" className="w-full" disabled={pending}>
            {pending ? "Salvataggio…" : "Salva cliente"}
          </Button>
        </form>
      </DialogContent>
    </Dialog>
  );
}
