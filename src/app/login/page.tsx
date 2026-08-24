"use client";

import { useActionState } from "react";
import Image from "next/image";
import { Lock } from "lucide-react";
import { Instagram } from "@/components/icons";
import { login } from "@/app/actions";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

export default function LoginPage() {
  const [state, formAction, pending] = useActionState(login, {});

  return (
    <main className="flex min-h-dvh flex-col items-center justify-center px-6 py-10">
      <div className="w-full max-w-sm">
        <div className="flex flex-col items-center text-center">
          <div className="relative h-40 w-40 overflow-hidden rounded-3xl shadow-[0_0_60px_rgba(0,255,0,0.25)]">
            <Image
              src="/logo.png"
              alt="Logo Mattia Amitrano Personal Trainer"
              fill
              sizes="160px"
              className="object-cover"
              priority
            />
          </div>
          <h1 className="mt-6 text-2xl font-extrabold tracking-tight">
            MATTIA <span className="text-neon">AMITRANO</span>
          </h1>
          <p className="mt-1 text-sm uppercase tracking-[0.3em] text-zinc-400">
            Personal Trainer
          </p>
        </div>

        <form action={formAction} className="mt-10 space-y-4">
          <div className="space-y-2">
            <Label htmlFor="password">Master Password</Label>
            <div className="relative">
              <Lock className="absolute left-4 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-500" />
              <Input
                id="password"
                name="password"
                type="password"
                placeholder="••••••••"
                autoComplete="current-password"
                required
                className="pl-11"
              />
            </div>
          </div>

          {state.error && (
            <p className="rounded-xl border border-red-900/60 bg-red-950/40 px-4 py-3 text-sm text-red-400">
              {state.error}
            </p>
          )}

          <Button type="submit" size="lg" className="w-full" disabled={pending}>
            {pending ? "Accesso in corso…" : "Accedi"}
          </Button>
        </form>

        <div className="mt-12 flex justify-center">
          <a
            href="https://www.instagram.com/pt_mattia_amitrano"
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-2 text-sm text-zinc-500 transition-colors hover:text-neon"
          >
            <Instagram className="h-4 w-4" />
            @pt_mattia_amitrano
          </a>
        </div>
      </div>
    </main>
  );
}
