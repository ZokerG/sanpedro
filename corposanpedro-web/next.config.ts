import type { NextConfig } from "next";
import path from "path";

const nextConfig: NextConfig = {
  // Raíz del monorepo (backend + web + app): Amplify construye desde aquí
  outputFileTracingRoot: path.join(__dirname, ".."),
};

export default nextConfig;
