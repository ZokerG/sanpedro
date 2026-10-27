"use client";

import { useState, useEffect, FormEvent } from "react";
import { Plus, Search, X, ChevronDown, UserRound, Phone, Mail, MapPin, Shield, CreditCard, Briefcase, Ban, Pencil } from "lucide-react";
import {
  fetchPersonal,
  crearPersonal,
  actualizarPersonal,
  desactivarPersonal,
  fetchBancos,
  fetchTiposCuenta,
  fetchRoles,
  type PersonalResponse,
  type PersonalRequest,
  type BancoDTO,
  type TipoCuentaDTO,
  type RolDTO,
} from "@/lib/api";

const TIPO_DOCUMENTO = {
  CEDULA_CIUDADANIA: "Cédula de Ciudadanía",
  CEDULA_EXTRANJERIA: "Cédula de Extranjería",
  PASAPORTE: "Pasaporte",
  TARJETA_IDENTIDAD: "Tarjeta de Identidad",
  NIT: "NIT",
} as const;

const TIPO_PERSONAL = {
  LOGISTICO: "Logístico",
  ADMINISTRATIVO: "Administrativo",
  PRENSA: "Prensa",
} as const;

function estadoBadge(activo: boolean) {
  return (
    <span
      style={{
        padding: "4px 10px",
        borderRadius: 20,
        fontSize: 11,
        fontWeight: 600,
        backgroundColor: activo ? "rgba(26,107,60,0.12)" : "rgba(176,160,144,0.12)",
        color: activo ? "var(--color-green)" : "var(--color-gray)",
      }}
    >
      {activo ? "Activo" : "Inactivo"}
    </span>
  );
}

export default function TrabajadoresPage() {
  const [personal, setPersonal] = useState<PersonalResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [search, setSearch] = useState("");
  const [filtroTipo, setFiltroTipo] = useState<string>("TODOS");

  // Form state
  const [showForm, setShowForm] = useState(false);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [formLoading, setFormLoading] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);

  // Catalogs
  const [bancos, setBancos] = useState<BancoDTO[]>([]);
  const [tiposCuenta, setTiposCuenta] = useState<TipoCuentaDTO[]>([]);
  const [roles, setRoles] = useState<RolDTO[]>([]);

  // Form fields
  const [primerNombre, setPrimerNombre] = useState("");
  const [segundoNombre, setSegundoNombre] = useState("");
  const [primerApellido, setPrimerApellido] = useState("");
  const [segundoApellido, setSegundoApellido] = useState("");
  const [tipoDocumento, setTipoDocumento] = useState("CEDULA_CIUDADANIA");
  const [numeroDocumento, setNumeroDocumento] = useState("");
  const [email, setEmail] = useState("");
  const [telefono, setTelefono] = useState("");
  const [fechaNacimiento, setFechaNacimiento] = useState("");
  const [direccion, setDireccion] = useState("");
  const [arl, setArl] = useState("");
  const [bancoId, setBancoId] = useState<number | "">("");
  const [tipoCuentaId, setTipoCuentaId] = useState<number | "">("");
  const [numeroCuenta, setNumeroCuenta] = useState("");
  const [tipoPersonal, setTipoPersonal] = useState("LOGISTICO");
  const [cargoId, setCargoId] = useState<number | "">("");
  const [numeroCamiseta, setNumeroCamiseta] = useState("");

  async function loadData() {
    setLoading(true);
    setError(null);
    try {
      const [p, b, t, r] = await Promise.all([
        fetchPersonal(),
        fetchBancos(),
        fetchTiposCuenta(),
        fetchRoles(),
      ]);
      setPersonal(p);
      setBancos(b.filter((x) => x.activo));
      setTiposCuenta(t.filter((x) => x.activo));
      setRoles(r);
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Error al cargar");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadData();
  }, []);

  function openCreate() {
    setEditingId(null);
    setPrimerNombre("");
    setSegundoNombre("");
    setPrimerApellido("");
    setSegundoApellido("");
    setTipoDocumento("CEDULA_CIUDADANIA");
    setNumeroDocumento("");
    setEmail("");
    setTelefono("");
    setFechaNacimiento("");
    setDireccion("");
    setArl("");
    setBancoId("");
    setTipoCuentaId("");
    setNumeroCuenta("");
    setTipoPersonal("LOGISTICO");
    setCargoId("");
    setNumeroCamiseta("");
    setFormError(null);
    setShowForm(true);
  }

  function openEdit(p: PersonalResponse) {
    setEditingId(p.id);
    setPrimerNombre(p.primerNombre);
    setSegundoNombre(p.segundoNombre || "");
    setPrimerApellido(p.primerApellido);
    setSegundoApellido(p.segundoApellido || "");
    setTipoDocumento(p.tipoDocumento);
    setNumeroDocumento(p.numeroDocumento);
    setEmail(p.email);
    setTelefono(p.telefono);
    setFechaNacimiento(p.fechaNacimiento || "");
    setDireccion(p.direccion);
    setArl(p.arl);
    setBancoId(p.bancoId);
    setTipoCuentaId(p.tipoCuentaBancariaId);
    setNumeroCuenta(p.numeroCuenta);
    setTipoPersonal(p.tipoPersonal);
    setCargoId(p.cargoId);
    setNumeroCamiseta(p.numeroCamiseta?.toString() || "");
    setFormError(null);
    setShowForm(true);
  }

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setFormLoading(true);
    setFormError(null);

    const data: PersonalRequest = {
      primerNombre,
      primerApellido,
      tipoDocumento,
      numeroDocumento,
      email,
      telefono,
      fechaNacimiento,
      direccion,
      arl,
      bancoId: bancoId as number,
      tipoCuentaBancariaId: tipoCuentaId as number,
      numeroCuenta,
      tipoPersonal,
      cargoId: cargoId as number,
    };

    if (segundoNombre) data.segundoNombre = segundoNombre;
    if (segundoApellido) data.segundoApellido = segundoApellido;
    if (numeroCamiseta) data.numeroCamiseta = parseInt(numeroCamiseta);

    try {
      if (editingId) {
        await actualizarPersonal(editingId, data);
      } else {
        await crearPersonal(data);
      }
      setShowForm(false);
      await loadData();
    } catch (e: unknown) {
      setFormError(e instanceof Error ? e.message : "Error al guardar");
    } finally {
      setFormLoading(false);
    }
  }

  async function handleDeactivate(id: number, nombre: string) {
    if (!confirm(`¿Desactivar a ${nombre}?`)) return;
    try {
      await desactivarPersonal(id);
      await loadData();
    } catch (e: unknown) {
      alert(e instanceof Error ? e.message : "Error");
    }
  }

  const filtered = personal.filter((p) => {
    const matchSearch =
      p.nombreCompleto.toLowerCase().includes(search.toLowerCase()) ||
      p.numeroDocumento.includes(search);
    const matchTipo = filtroTipo === "TODOS" || p.tipoPersonal === filtroTipo;
    return matchSearch && matchTipo;
  });

  return (
    <div>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 24 }}>
        <div>
          <h1 style={{ fontSize: 24, fontWeight: 700, color: "var(--color-dark-brown)" }}>Trabajadores</h1>
          <p style={{ fontSize: 14, color: "var(--color-gray)", marginTop: 4 }}>
            {personal.length} registrados · {personal.filter((p) => p.activo).length} activos
          </p>
        </div>
        <button
          onClick={openCreate}
          style={{
            display: "flex", alignItems: "center", gap: 8, padding: "10px 20px",
            borderRadius: 12, border: "none", cursor: "pointer", fontWeight: 600, fontSize: 13,
            backgroundColor: "var(--color-primary)", color: "#FFF",
          }}
        >
          <Plus size={18} />
          Nuevo trabajador
        </button>
      </div>

      {/* Filters */}
      <div style={{ display: "flex", gap: 12, marginBottom: 20 }}>
        <div style={{ position: "relative", flex: 1, maxWidth: 360 }}>
          <Search
            size={16}
            style={{ position: "absolute", left: 12, top: 11, color: "var(--color-gray)" }}
          />
          <input
            type="text"
            placeholder="Buscar por nombre o documento..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            style={{
              width: "100%", padding: "10px 10px 10px 36px",
              borderRadius: 12, border: "1px solid var(--color-beige)",
              fontSize: 13, outline: "none", backgroundColor: "#FFF",
            }}
          />
        </div>
        <select
          value={filtroTipo}
          onChange={(e) => setFiltroTipo(e.target.value)}
          style={{
            padding: "10px 14px", borderRadius: 12, border: "1px solid var(--color-beige)",
            fontSize: 13, outline: "none", backgroundColor: "#FFF", color: "var(--color-dark-brown)",
            cursor: "pointer",
          }}
        >
          <option value="TODOS">Todos los tipos</option>
          {Object.entries(TIPO_PERSONAL).map(([k, v]) => (
            <option key={k} value={k}>{v}</option>
          ))}
        </select>
      </div>

      {/* Error */}
      {error && (
        <div style={{ padding: 16, borderRadius: 12, marginBottom: 16, backgroundColor: "rgba(192,57,43,0.08)", color: "var(--color-primary)", fontSize: 13 }}>
          {error}
          <button onClick={loadData} style={{ marginLeft: 12, fontWeight: 600, cursor: "pointer", border: "none", background: "none", color: "var(--color-primary)" }}>
            Reintentar
          </button>
        </div>
      )}

      {/* Loading */}
      {loading && (
        <div style={{ textAlign: "center", padding: 40, color: "var(--color-gray)" }}>
          <div style={{ width: 32, height: 32, border: "3px solid var(--color-beige)", borderTopColor: "var(--color-primary)", borderRadius: "50%", animation: "spin 0.8s linear infinite", margin: "0 auto 12px" }} />
          Cargando trabajadores...
        </div>
      )}

      {/* Table */}
      {!loading && (
        <div style={{ overflowX: "auto", borderRadius: 16, border: "1px solid var(--color-beige)", backgroundColor: "#FFF" }}>
          <table style={{ width: "100%", borderCollapse: "collapse" }}>
            <thead>
              <tr style={{ borderBottom: "1px solid var(--color-beige)" }}>
                {["Trabajador", "Documento", "Contacto", "Tipo", "Cargo", "Banco", "Estado", ""].map((h) => (
                  <th
                    key={h}
                    style={{
                      padding: "12px 16px", textAlign: "left", fontSize: 11,
                      fontWeight: 700, color: "var(--color-gray)", textTransform: "uppercase", letterSpacing: 0.5,
                    }}
                  >
                    {h}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {filtered.map((p) => (
                <tr
                  key={p.id}
                  style={{ borderBottom: "1px solid rgba(240,237,232,0.5)", transition: "background 0.15s" }}
                  onMouseEnter={(e) => (e.currentTarget.style.background = "rgba(240,237,232,0.3)")}
                  onMouseLeave={(e) => (e.currentTarget.style.background = "")}
                >
                  <td style={{ padding: "12px 16px" }}>
                    <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
                      <div
                        style={{
                          width: 36, height: 36, borderRadius: 10, display: "flex", alignItems: "center", justifyContent: "center",
                          fontWeight: 700, fontSize: 13, backgroundColor: "var(--color-dark-brown)", color: "#FFF",
                        }}
                      >
                        {p.primerNombre[0]}{p.primerApellido[0]}
                      </div>
                      <div>
                        <div style={{ fontWeight: 600, fontSize: 13, color: "var(--color-dark-brown)" }}>
                          {p.nombreCompleto}
                        </div>
                        <div style={{ fontSize: 11, color: "var(--color-gray)" }}>
                          #{p.numeroCamiseta ?? "-"}
                        </div>
                      </div>
                    </div>
                  </td>
                  <td style={{ padding: "12px 16px", fontSize: 13, color: "var(--color-dark-brown)" }}>
                    <div>{p.numeroDocumento}</div>
                    <div style={{ fontSize: 11, color: "var(--color-gray)" }}>
                      {TIPO_DOCUMENTO[p.tipoDocumento as keyof typeof TIPO_DOCUMENTO] || p.tipoDocumento}
                    </div>
                  </td>
                  <td style={{ padding: "12px 16px", fontSize: 12, color: "var(--color-dark-brown)" }}>
                    <div style={{ display: "flex", alignItems: "center", gap: 4 }}>
                      <Mail size={12} style={{ color: "var(--color-gray)" }} />
                      {p.email}
                    </div>
                    <div style={{ display: "flex", alignItems: "center", gap: 4, marginTop: 2 }}>
                      <Phone size={12} style={{ color: "var(--color-gray)" }} />
                      {p.telefono}
                    </div>
                  </td>
                  <td style={{ padding: "12px 16px" }}>
                    <span style={{
                      padding: "3px 10px", borderRadius: 20, fontSize: 11, fontWeight: 600,
                      backgroundColor:
                        p.tipoPersonal === "LOGISTICO" ? "rgba(192,57,43,0.1)" :
                        p.tipoPersonal === "ADMINISTRATIVO" ? "rgba(26,107,60,0.1)" :
                        "rgba(240,165,0,0.1)",
                      color:
                        p.tipoPersonal === "LOGISTICO" ? "var(--color-primary)" :
                        p.tipoPersonal === "ADMINISTRATIVO" ? "var(--color-green)" :
                        "var(--color-gold)",
                    }}>
                      {TIPO_PERSONAL[p.tipoPersonal as keyof typeof TIPO_PERSONAL]}
                    </span>
                  </td>
                  <td style={{ padding: "12px 16px", fontSize: 13, color: "var(--color-dark-brown)" }}>
                    {p.cargoNombre}
                  </td>
                  <td style={{ padding: "12px 16px", fontSize: 12, color: "var(--color-dark-brown)" }}>
                    <div>{p.bancoNombre}</div>
                    <div style={{ fontSize: 11, color: "var(--color-gray)" }}>
                      {p.tipoCuentaBancariaNombre} · ...{p.numeroCuenta.slice(-4)}
                    </div>
                  </td>
                  <td style={{ padding: "12px 16px" }}>
                    {estadoBadge(p.activo)}
                  </td>
                  <td style={{ padding: "12px 16px" }}>
                    <div style={{ display: "flex", gap: 6 }}>
                      <button
                        onClick={() => openEdit(p)}
                        title="Editar"
                        style={{
                          padding: 6, borderRadius: 8, border: "none", cursor: "pointer",
                          backgroundColor: "rgba(240,237,232,0.5)",
                        }}
                      >
                        <Pencil size={14} style={{ color: "var(--color-dark-brown)" }} />
                      </button>
                      {p.activo && (
                        <button
                          onClick={() => handleDeactivate(p.id, p.nombreCompleto)}
                          title="Desactivar"
                          style={{
                            padding: 6, borderRadius: 8, border: "none", cursor: "pointer",
                            backgroundColor: "rgba(192,57,43,0.08)",
                          }}
                        >
                          <Ban size={14} style={{ color: "var(--color-primary)" }} />
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
              {filtered.length === 0 && (
                <tr>
                  <td colSpan={8} style={{ padding: 40, textAlign: "center", color: "var(--color-gray)", fontSize: 14 }}>
                    {search || filtroTipo !== "TODOS"
                      ? "No se encontraron trabajadores con esos filtros"
                      : "No hay trabajadores registrados"}
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      )}

      {/* Form Modal */}
      {showForm && (
        <div
          style={{
            position: "fixed", inset: 0, zIndex: 50, display: "flex", alignItems: "flex-start",
            justifyContent: "center", paddingTop: 40, paddingBottom: 40,
            backgroundColor: "rgba(0,0,0,0.5)",
          }}
          onClick={(e) => { if (e.target === e.currentTarget) setShowForm(false); }}
        >
          <div
            style={{
              backgroundColor: "#FFF", borderRadius: 20, width: "100%", maxWidth: 640, maxHeight: "85vh",
              overflow: "auto", boxShadow: "0 20px 60px rgba(0,0,0,0.15)",
            }}
          >
            {/* Header */}
            <div style={{
              display: "flex", justifyContent: "space-between", alignItems: "center",
              padding: "20px 24px", borderBottom: "1px solid var(--color-beige)",
              position: "sticky", top: 0, backgroundColor: "#FFF", borderTopLeftRadius: 20, borderTopRightRadius: 20, zIndex: 1,
            }}>
              <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
                <div style={{
                  width: 40, height: 40, borderRadius: 12, display: "flex", alignItems: "center", justifyContent: "center",
                  backgroundColor: "rgba(192,57,43,0.1)",
                }}>
                  <UserRound size={20} style={{ color: "var(--color-primary)" }} />
                </div>
                <div>
                  <h2 style={{ fontSize: 17, fontWeight: 700, color: "var(--color-dark-brown)" }}>
                    {editingId ? "Editar trabajador" : "Nuevo trabajador"}
                  </h2>
                  <p style={{ fontSize: 12, color: "var(--color-gray)" }}>
                    Completa todos los campos obligatorios
                  </p>
                </div>
              </div>
              <button
                onClick={() => setShowForm(false)}
                style={{ padding: 8, borderRadius: 10, border: "none", cursor: "pointer", backgroundColor: "transparent" }}
              >
                <X size={20} style={{ color: "var(--color-gray)" }} />
              </button>
            </div>

            {/* Form */}
            <form onSubmit={handleSubmit} style={{ padding: "24px", display: "flex", flexDirection: "column", gap: 20 }}>
              {/* Identidad */}
              <fieldset style={fieldsetStyle}>
                <legend style={legendStyle}><Shield size={14} /> Datos de Identidad</legend>
                <div style={rowStyle}>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Primer nombre *</label>
                    <input style={inputStyle} value={primerNombre} onChange={(e) => setPrimerNombre(e.target.value)} required />
                  </div>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Segundo nombre</label>
                    <input style={inputStyle} value={segundoNombre} onChange={(e) => setSegundoNombre(e.target.value)} />
                  </div>
                </div>
                <div style={rowStyle}>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Primer apellido *</label>
                    <input style={inputStyle} value={primerApellido} onChange={(e) => setPrimerApellido(e.target.value)} required />
                  </div>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Segundo apellido</label>
                    <input style={inputStyle} value={segundoApellido} onChange={(e) => setSegundoApellido(e.target.value)} />
                  </div>
                </div>
                <div style={rowStyle}>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Tipo documento *</label>
                    <select style={selectStyle} value={tipoDocumento} onChange={(e) => setTipoDocumento(e.target.value)}>
                      {Object.entries(TIPO_DOCUMENTO).map(([k, v]) => (
                        <option key={k} value={k}>{v}</option>
                      ))}
                    </select>
                  </div>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Número documento *</label>
                    <input style={inputStyle} value={numeroDocumento} onChange={(e) => setNumeroDocumento(e.target.value)} required />
                  </div>
                </div>
              </fieldset>

              {/* Contacto */}
              <fieldset style={fieldsetStyle}>
                <legend style={legendStyle}><Mail size={14} /> Datos de Contacto</legend>
                <div style={rowStyle}>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Correo electrónico *</label>
                    <input style={inputStyle} type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
                  </div>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Teléfono *</label>
                    <input style={inputStyle} value={telefono} onChange={(e) => setTelefono(e.target.value)} required />
                  </div>
                </div>
                <div style={rowStyle}>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Fecha nacimiento *</label>
                    <input style={inputStyle} type="date" value={fechaNacimiento} onChange={(e) => setFechaNacimiento(e.target.value)} required />
                  </div>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>ARL *</label>
                    <input style={inputStyle} value={arl} onChange={(e) => setArl(e.target.value)} required placeholder="Ej: SURA, ARL POSITIVA" />
                  </div>
                </div>
                <div style={rowStyle}>
                  <div style={{ ...inputGroupStyle, flex: 1 }}>
                    <label style={labelStyle}>Dirección *</label>
                    <input style={inputStyle} value={direccion} onChange={(e) => setDireccion(e.target.value)} required />
                  </div>
                </div>
              </fieldset>

              {/* Bancarios */}
              <fieldset style={fieldsetStyle}>
                <legend style={legendStyle}><CreditCard size={14} /> Datos Bancarios</legend>
                <div style={rowStyle}>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Banco *</label>
                    <select style={selectStyle} value={bancoId} onChange={(e) => setBancoId(e.target.value ? Number(e.target.value) : "")} required>
                      <option value="">Seleccionar...</option>
                      {bancos.map((b) => (
                        <option key={b.id} value={b.id}>{b.nombre.replace(/_/g, " ")}</option>
                      ))}
                    </select>
                  </div>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Tipo de cuenta *</label>
                    <select style={selectStyle} value={tipoCuentaId} onChange={(e) => setTipoCuentaId(e.target.value ? Number(e.target.value) : "")} required>
                      <option value="">Seleccionar...</option>
                      {tiposCuenta.map((t) => (
                        <option key={t.id} value={t.id}>{t.nombre.replace(/_/g, " ")}</option>
                      ))}
                    </select>
                  </div>
                </div>
                <div style={rowStyle}>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Número de cuenta *</label>
                    <input style={inputStyle} value={numeroCuenta} onChange={(e) => setNumeroCuenta(e.target.value)} required />
                  </div>
                </div>
              </fieldset>

              {/* Clasificación */}
              <fieldset style={fieldsetStyle}>
                <legend style={legendStyle}><Briefcase size={14} /> Clasificación</legend>
                <div style={rowStyle}>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Tipo de personal *</label>
                    <select style={selectStyle} value={tipoPersonal} onChange={(e) => setTipoPersonal(e.target.value)}>
                      {Object.entries(TIPO_PERSONAL).map(([k, v]) => (
                        <option key={k} value={k}>{v}</option>
                      ))}
                    </select>
                  </div>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Cargo *</label>
                    <select style={selectStyle} value={cargoId} onChange={(e) => setCargoId(e.target.value ? Number(e.target.value) : "")} required>
                      <option value="">Seleccionar...</option>
                      {roles
                        .filter((r) => !["SUPER_ADMIN", "ADMIN_LOGISTICA", "ADMIN_PRENSA", "ADMIN_ADMINISTRATIVO"].includes(r.nombre))
                        .map((r) => (
                          <option key={r.id} value={r.id}>{r.nombre.replace(/_/g, " ")}</option>
                        ))}
                    </select>
                  </div>
                </div>
                <div style={rowStyle}>
                  <div style={inputGroupStyle}>
                    <label style={labelStyle}>Número de camiseta</label>
                    <input
                      style={inputStyle}
                      type="number"
                      value={numeroCamiseta}
                      onChange={(e) => setNumeroCamiseta(e.target.value)}
                      placeholder="Solo para Logístico"
                    />
                  </div>
                </div>
              </fieldset>

              {formError && (
                <div style={{ padding: 12, borderRadius: 10, backgroundColor: "rgba(192,57,43,0.08)", color: "var(--color-primary)", fontSize: 13 }}>
                  {formError}
                </div>
              )}

              <div style={{ display: "flex", gap: 12, justifyContent: "flex-end", paddingTop: 8 }}>
                <button
                  type="button"
                  onClick={() => setShowForm(false)}
                  style={{
                    padding: "10px 20px", borderRadius: 12, border: "1px solid var(--color-beige)",
                    backgroundColor: "#FFF", cursor: "pointer", fontSize: 13, fontWeight: 600,
                    color: "var(--color-dark-brown)",
                  }}
                >
                  Cancelar
                </button>
                <button
                  type="submit"
                  disabled={formLoading}
                  style={{
                    padding: "10px 24px", borderRadius: 12, border: "none", cursor: "pointer",
                    fontSize: 13, fontWeight: 700, color: "#FFF",
                    backgroundColor: formLoading ? "var(--color-gray)" : "var(--color-primary)",
                  }}
                >
                  {formLoading
                    ? "Guardando..."
                    : editingId
                    ? "Actualizar"
                    : "Crear trabajador"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}

const fieldsetStyle: React.CSSProperties = {
  border: "1px solid var(--color-beige)",
  borderRadius: 14,
  padding: "16px 20px",
};

const legendStyle: React.CSSProperties = {
  display: "flex",
  alignItems: "center",
  gap: 6,
  fontSize: 12,
  fontWeight: 700,
  color: "var(--color-dark-brown)",
  textTransform: "uppercase",
  letterSpacing: 0.5,
  padding: "0 6px",
};

const rowStyle: React.CSSProperties = {
  display: "flex",
  gap: 14,
  marginTop: 12,
};

const inputGroupStyle: React.CSSProperties = {
  flex: 1,
};

const labelStyle: React.CSSProperties = {
  display: "block",
  fontSize: 12,
  fontWeight: 600,
  color: "var(--color-gray)",
  marginBottom: 5,
};

const inputStyle: React.CSSProperties = {
  width: "100%",
  padding: "9px 12px",
  borderRadius: 10,
  border: "1px solid var(--color-beige)",
  fontSize: 13,
  outline: "none",
  color: "var(--color-dark-brown)",
  backgroundColor: "#FDFAF5",
  boxSizing: "border-box",
};

const selectStyle: React.CSSProperties = {
  ...inputStyle,
  cursor: "pointer",
  appearance: "auto",
};
