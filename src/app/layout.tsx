import type { Metadata, Viewport } from "next";
import { Inter } from "next/font/google";
import "./globals.css";

const inter = Inter({ subsets: ["latin"], variable: "--font-inter" });

export const metadata: Metadata = {
  title: "Mattia Amitrano · Personal Trainer",
  description: "Gestionale appuntamenti e clienti — Mattia Amitrano Personal Trainer",
  icons: { icon: "/logo.png", apple: "/logo.png" },
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  maximumScale: 1,
  themeColor: "#000000",
};

export default function RootLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="it" className="dark">
      <body className={`${inter.variable} font-sans antialiased min-h-dvh bg-black text-white`}>
        {children}
      </body>
    </html>
  );
}
