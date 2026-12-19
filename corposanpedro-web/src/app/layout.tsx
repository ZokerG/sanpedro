import type { Metadata } from "next";
import "./globals.css";
import { brand } from "@/config/brand";
import { MarcaProvider } from "./MarcaProvider";
import { SCRIPT_MARCA_TEMPRANA } from "@/lib/marca";

// Amplify sirve las páginas estáticas como HTML aunque Next pida el formato de navegación (RSC),
// y eso obliga a recargar toda la página en cada cambio de sección. Renderizadas en el servidor, sí responde bien.
export const dynamic = "force-dynamic";

export const metadata: Metadata = {
  title: brand.title,
  description: brand.description,
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="es" suppressHydrationWarning>
      <head>
        {/* Aplica los colores de la empresa guardados antes de pintar, para que no parpadeen los anteriores */}
        <script dangerouslySetInnerHTML={{ __html: SCRIPT_MARCA_TEMPRANA }} />
      </head>
      <body>
        <MarcaProvider>{children}</MarcaProvider>
      </body>
    </html>
  );
}
