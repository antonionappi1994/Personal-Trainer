import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // I driver libSQL usano require dinamici: vanno esclusi dal bundling server
  serverExternalPackages: ["@prisma/adapter-libsql", "@libsql/client", "libsql", "@libsql/hrana-client", "@libsql/isomorphic-fetch", "@libsql/isomorphic-ws"],
};

export default nextConfig;
