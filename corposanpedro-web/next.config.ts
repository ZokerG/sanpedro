import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // La web no usa nada fuera de su carpeta. Debe ser esta misma carpeta: el adaptador de Amplify (OpenNext)
  // busca el paquete en .next/standalone/.next; con otra raíz queda anidado y el despliegue falla.
  outputFileTracingRoot: __dirname,
};

export default nextConfig;
