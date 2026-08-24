"use client";

import Image from "next/image";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { CalendarDays, Users, LogOut } from "lucide-react";
import { Instagram } from "@/components/icons";
import { logout } from "@/app/actions";
import { cn } from "@/lib/utils";

const NAV_ITEMS = [
  { href: "/", label: "Calendario", icon: CalendarDays },
  { href: "/clients", label: "Clienti", icon: Users },
];

function isActive(pathname: string, href: string): boolean {
  if (href === "/") return pathname === "/";
  return pathname === href || pathname.startsWith(href + "/");
}

export function AppShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();

  return (
    <div className="flex min-h-dvh flex-col">
      {/* Header */}
      <header className="no-print sticky top-0 z-40 border-b border-zinc-900 bg-black/90 backdrop-blur">
        <div className="mx-auto flex h-16 w-full max-w-5xl items-center justify-between gap-3 px-4">
          <Link href="/" className="flex items-center gap-3">
            <div className="relative h-10 w-10 overflow-hidden rounded-xl">
              <Image
                src="/logo.png"
                alt="Logo"
                fill
                sizes="40px"
                className="object-cover"
                priority
              />
            </div>
            <div className="leading-tight">
              <p className="text-sm font-extrabold tracking-tight">
                MATTIA <span className="text-neon">AMITRANO</span>
              </p>
              <p className="text-[10px] uppercase tracking-[0.25em] text-zinc-500">
                Personal Trainer
              </p>
            </div>
          </Link>

          {/* Nav desktop */}
          <nav className="hidden items-center gap-1 md:flex">
            {NAV_ITEMS.map((item) => (
              <Link
                key={item.href}
                href={item.href}
                className={cn(
                  "flex items-center gap-2 rounded-xl px-4 py-2 text-sm font-medium transition-colors",
                  isActive(pathname, item.href)
                    ? "bg-neon-faint text-neon"
                    : "text-zinc-400 hover:bg-zinc-900 hover:text-white"
                )}
              >
                <item.icon className="h-4 w-4" />
                {item.label}
              </Link>
            ))}
            <form action={logout}>
              <button
                type="submit"
                className="ml-2 flex cursor-pointer items-center gap-2 rounded-xl px-4 py-2 text-sm font-medium text-zinc-400 transition-colors hover:bg-zinc-900 hover:text-red-400"
              >
                <LogOut className="h-4 w-4" />
                Esci
              </button>
            </form>
          </nav>

          {/* Logout mobile */}
          <form action={logout} className="md:hidden">
            <button
              type="submit"
              aria-label="Esci"
              className="cursor-pointer rounded-xl p-2 text-zinc-400 transition-colors hover:text-red-400"
            >
              <LogOut className="h-5 w-5" />
            </button>
          </form>
        </div>
      </header>

      {/* Contenuto */}
      <main className="mx-auto w-full max-w-5xl flex-1 px-4 py-5 pb-28 md:pb-10">
        {children}
      </main>

      {/* Footer (desktop) */}
      <footer className="no-print hidden border-t border-zinc-900 py-5 md:block">
        <div className="mx-auto flex max-w-5xl items-center justify-between px-4 text-sm text-zinc-500">
          <p>© {new Date().getFullYear()} Mattia Amitrano · Personal Trainer</p>
          <a
            href="https://www.instagram.com/pt_mattia_amitrano"
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-2 transition-colors hover:text-neon"
          >
            <Instagram className="h-4 w-4" />
            @pt_mattia_amitrano
          </a>
        </div>
      </footer>

      {/* Bottom nav mobile (stile app nativa) */}
      <nav className="no-print fixed inset-x-0 bottom-0 z-40 border-t border-zinc-900 bg-black/95 backdrop-blur md:hidden">
        <div className="mx-auto grid max-w-md grid-cols-3 px-2 pb-[env(safe-area-inset-bottom)]">
          {NAV_ITEMS.map((item) => (
            <Link
              key={item.href}
              href={item.href}
              className={cn(
                "flex flex-col items-center gap-1 py-3 text-[11px] font-medium transition-colors",
                isActive(pathname, item.href) ? "text-neon" : "text-zinc-500"
              )}
            >
              <item.icon className="h-5 w-5" />
              {item.label}
            </Link>
          ))}
          <a
            href="https://www.instagram.com/pt_mattia_amitrano"
            target="_blank"
            rel="noopener noreferrer"
            className="flex flex-col items-center gap-1 py-3 text-[11px] font-medium text-zinc-500 transition-colors hover:text-neon"
          >
            <Instagram className="h-5 w-5" />
            Instagram
          </a>
        </div>
      </nav>
    </div>
  );
}
