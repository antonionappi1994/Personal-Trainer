import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // I driver libSQL usano require dinamici: vanno esclusi dal bundling server
  serverExternalPackages: ["@prisma/adapter-libsql", "@libsql/client", "libsql", "@libsql/hrana-client", "@libsql/isomorphic-fetch", "@libsql/isomorphic-ws"],
  // Il gioco "Mosquito Invasion" è una pagina statica in public/: /mosquito-invasion apre il suo index.html
  async rewrites() {
    return [{ source: "/mosquito-invasion", destination: "/mosquito-invasion/index.html" }];
  },
};

export default nextConfig;
