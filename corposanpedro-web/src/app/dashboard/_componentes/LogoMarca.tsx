"use client";

import { useState } from "react";
import { iniciales, urlLogo, type Marca } from "@/lib/marca";

/** Logo de la empresa, o sus iniciales sobre el color principal si no hay logo (o no carga). */
export function LogoMarca({ marca, tamano, radio = 12 }: { marca: Marca; tamano: number; radio?: number }) {
  const [fallo, setFallo] = useState<number | null>(null);
  const url = urlLogo(marca.logoVersion);
  if (url && fallo !== marca.logoVersion) {
    return (
      // eslint-disable-next-line @next/next/no-img-element
      <img src={url} alt={`Logo de ${marca.nombreComercial}`} width={tamano} height={tamano}
        onError={() => setFallo(marca.logoVersion)}
        style={{ width: tamano, height: tamano, objectFit: "contain", borderRadius: radio, backgroundColor: "#FFF", flexShrink: 0 }} />
    );
  }
  return (
    <div aria-hidden style={{
      width: tamano, height: tamano, borderRadius: radio, flexShrink: 0, display: "flex", alignItems: "center", justifyContent: "center",
      background: "linear-gradient(135deg, var(--color-primary), color-mix(in srgb, var(--color-primary) 75%, white))",
    }}>
      <span style={{ color: "#FFF", fontWeight: 700, fontSize: Math.round(tamano * 0.36) }}>{iniciales(marca.nombreComercial)}</span>
    </div>
  );
}
