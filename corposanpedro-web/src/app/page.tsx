"use client";

import { useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { login, setToken } from "@/lib/api";
import { LogIn } from "lucide-react";
import { brand } from "@/config/brand";
import { useMarca } from "./MarcaProvider";
import { LogoMarca } from "./dashboard/_componentes/LogoMarca";
import { Turnstile, TURNSTILE_SITE_KEY, type TurnstileRef } from "./Turnstile";

export default function LoginPage() {
  const { marca } = useMarca();
  const router = useRouter();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const [captcha, setCaptcha] = useState<string | null>(null);
  const turnstile = useRef<TurnstileRef>(null);
  const faltaCaptcha = !!TURNSTILE_SITE_KEY && !captcha;

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (faltaCaptcha) {
      setError("Espera a que termine la verificación de seguridad.");
      return;
    }
    setError("");
    setLoading(true);
    try {
      const data = await login(email, password, captcha);
      setToken(data.token);
      localStorage.setItem("token", data.token);
      // Solo correo y rol (para mostrar u ocultar opciones; el backend valida los permisos)
      localStorage.setItem("user", JSON.stringify({ correo: data.correo, rol: data.rol }));
      const volverA = sessionStorage.getItem("volverA");
      sessionStorage.removeItem("volverA");
      router.push(volverA && volverA.startsWith("/dashboard") ? volverA : "/dashboard");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Error al iniciar sesión");
      // El token del captcha es de un solo uso: tras un intento fallido se pide uno nuevo
      turnstile.current?.reiniciar();
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="min-h-screen flex items-center justify-center p-4">
      <div className="w-full max-w-md">
        <div className="text-center mb-8">
          <div style={{ display: "flex", justifyContent: "center", marginBottom: 16 }}>
            <LogoMarca marca={marca} tamano={80} radio={18} />
          </div>
          <h1 className="text-2xl font-bold" style={{ color: "var(--color-dark-brown)" }}>
            {marca.nombreComercial}
          </h1>
          <p className="mt-2 text-sm" style={{ color: "var(--color-gray)" }}>
            Panel de Gestión Operativa
          </p>
        </div>

        <form onSubmit={handleSubmit} className="bg-white rounded-2xl p-8 shadow-sm border"
              style={{ borderColor: "var(--color-beige)" }}>
          {error && (
            <div className="mb-4 p-3 rounded-lg text-sm"
                 style={{ backgroundColor: "#FDECEA", color: "var(--color-primary)" }}>
              {error}
            </div>
          )}

          <div className="mb-4">
            <label className="block text-sm font-medium mb-1" style={{ color: "var(--color-dark-brown)" }}>
              Email
            </label>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
              className="w-full px-4 py-3 rounded-xl border focus:outline-none focus:ring-2 text-sm"
              style={{
                borderColor: "var(--color-beige)",
                "--tw-ring-color": "var(--color-primary)",
              } as React.CSSProperties}
              placeholder={brand.emailPlaceholder}
            />
          </div>

          <div className="mb-6">
            <label className="block text-sm font-medium mb-1" style={{ color: "var(--color-dark-brown)" }}>
              Contraseña
            </label>
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
              className="w-full px-4 py-3 rounded-xl border focus:outline-none focus:ring-2 text-sm"
              style={{
                borderColor: "var(--color-beige)",
              }}
              placeholder="••••••••"
            />
          </div>

          <Turnstile ref={turnstile} onToken={setCaptcha} />

          <button
            type="submit"
            disabled={loading || faltaCaptcha}
            className="w-full py-3 rounded-xl text-white font-semibold flex items-center justify-center gap-2 transition-opacity"
            style={{ backgroundColor: "var(--color-primary)", opacity: loading || faltaCaptcha ? 0.7 : 1 }}
          >
            <LogIn size={18} />
            {loading ? "Ingresando..." : "Ingresar"}
          </button>
        </form>
      </div>
    </div>
  );
}
