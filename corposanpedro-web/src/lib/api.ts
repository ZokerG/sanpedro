import { seguir } from "./operaciones";
const API_BASE = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080/api";

let token: string | null = null;

export function setToken(t: string | null) {
  token = t;
}

/**
 * Token actual. Tras recargar la página la variable está vacía hasta que el layout la restaura, pero las pantallas
 * ya piden datos antes: por eso se lee de localStorage en el momento, y ninguna petición sale sin token.
 */
export function getToken(): string | null {
  if (!token && typeof window !== "undefined") token = localStorage.getItem("token");
  return token;
}

// ─── Sesión deslizante ───────────────────────────────────────────────────────
// Mientras se usa el panel, el token se renueva solo cuando ya pasó la mitad de su vida.

let renovando = false;
let ultimoIntento = 0;

function venceEn(t: string): number | null {
  try {
    const p = JSON.parse(atob(t.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")));
    return typeof p.exp === "number" && typeof p.iat === "number" ? p.exp * 1000 : null;
  } catch {
    return null;
  }
}

function mitadDeVida(t: string): boolean {
  try {
    const p = JSON.parse(atob(t.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")));
    return Date.now() > ((p.iat + p.exp) / 2) * 1000;
  } catch {
    return false;
  }
}

function renovarSiHaceFalta() {
  const t = getToken();
  if (!t || renovando || Date.now() - ultimoIntento < 5 * 60_000) return;
  const vence = venceEn(t);
  if (vence === null || vence < Date.now() || !mitadDeVida(t)) return;
  renovando = true;
  ultimoIntento = Date.now();
  fetch(`${API_BASE}/auth/renovar`, { method: "POST", headers: { Authorization: `Bearer ${t}` } })
    .then((r) => (r.ok ? r.json() : null))
    .then((d) => {
      if (d?.token) {
        setToken(d.token);
        try { localStorage.setItem("token", d.token); } catch { /* modo privado */ }
      }
    })
    .catch(() => { /* se reintenta en la próxima petición */ })
    .finally(() => { renovando = false; });
}

/** Sesión vencida o inválida: se limpia y se vuelve al login, recordando a dónde iba. */
function sesionExpirada() {
  if (typeof window === "undefined") return;
  token = null;
  localStorage.removeItem("token");
  const destino = window.location.pathname + window.location.search;
  if (window.location.pathname !== "/") {
    sessionStorage.setItem("volverA", destino);
    window.location.href = "/";
  }
}

function request(path: string, options: RequestInit = {}) {
  return seguir(options.method ?? "GET", path, hacerRequest(path, options));
}

async function hacerRequest(path: string, options: RequestInit = {}) {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    ...(options.headers as Record<string, string>),
  };

  const t = getToken();
  if (t) {
    headers["Authorization"] = `Bearer ${t}`;
  }

  const res = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers,
  });

  if (res.status === 401) {
    sesionExpirada();
    throw new Error("Sesión expirada");
  }
  if (res.ok) renovarSiHaceFalta();

  if (res.status === 204) return null;

  const text = await res.text();
  if (!text) {
    if (!res.ok) {
      throw new Error(res.status === 403 ? "No tienes permisos para esta acción" : `Error ${res.status}`);
    }
    return null;
  }

  const data = JSON.parse(text);

  if (!res.ok) {
    throw new Error(data.message || data.error || `Error ${res.status}`);
  }

  return data;
}

export const api = {
  post: (path: string, body: unknown) =>
    request(path, { method: "POST", body: JSON.stringify(body) }),
  get: (path: string) => request(path),
  put: (path: string, body: unknown) =>
    request(path, { method: "PUT", body: JSON.stringify(body) }),
  patch: (path: string, body: unknown) =>
    request(path, { method: "PATCH", body: JSON.stringify(body) }),
  del: (path: string) => request(path, { method: "DELETE" }),
};

// ─── Contadores de la barra lateral ─────────────────────────────────────────
// La barra lateral no recarga en cada navegación: las acciones que cambian un contador lo avisan.
export type ContadorPanel = "compras" | "correos";
export const EVENTO_CONTADORES = "panel:contadores";
export function avisarContador(contador: ContadorPanel) {
  if (typeof window !== "undefined") window.dispatchEvent(new CustomEvent(EVENTO_CONTADORES, { detail: contador }));
}
async function yAvisar<T>(contador: ContadorPanel, peticion: Promise<T>): Promise<T> {
  const r = await peticion;
  avisarContador(contador);
  return r;
}

// Auth
export async function login(email: string, password: string, captcha?: string | null) {
  const data = await api.post("/auth/login", { correo: email, contrasena: password, captcha: captcha || null });
  if (data.token) setToken(data.token);
  return data;
}

// ─── Personal ───────────────────────────────────────────────────────────────

export interface PersonalResponse {
  id: number;
  primerNombre: string;
  segundoNombre: string | null;
  primerApellido: string;
  segundoApellido: string | null;
  nombreCompleto: string;
  tipoDocumento: string;
  numeroDocumento: string;
  email: string;
  telefono: string;
  fechaNacimiento: string;
  direccion: string;
  arl: string;
  bancoId: number;
  bancoNombre: string;
  tipoCuentaBancariaId: number;
  tipoCuentaBancariaNombre: string;
  numeroCuenta: string;
  tipoPersonalId: number | null;
  tipoPersonalNombre: string | null;
  cargoId: number;
  cargoNombre: string;
  /** Perfil de acceso al panel (null = sin acceso). */
  perfilAccesoNombre?: string | null;
  plantaId: number | null;
  plantaNombre: string | null;
  areaId: number | null;
  areaNombre: string | null;
  turnoId: number | null;
  turnoNombre: string | null;
  tallaCamisa: string | null;
  tallaPantalon: string | null;
  tallaCalzado: string | null;
  codigoQr: string | null;
  activo: boolean;
  documentosCompletos: boolean;
  usuarioEmail: string | null;
  biometria: EstadoBiometria;
}

/** Registro facial del trabajador. */
export type EstadoBiometria = "SIN_REGISTRO" | "REGISTRADO" | "NO_AUTORIZA" | "REVOCADO";

export interface BiometriaDetalleDTO {
  personalId: number;
  nombrePersonal: string;
  estado: EstadoBiometria;
  fechaAutorizacion: string | null;
  registradaPor: string | null;
  textoVersion: string | null;
  firmaUrl: string | null;
  observacion: string | null;
  revocadaPor: string | null;
  fechaRevocacion: string | null;
  fotos: { id: number; url: string; fecha: string; registradaPor: string }[];
}

export async function fetchBiometria(personalId: number): Promise<BiometriaDetalleDTO> {
  return api.get(`/personal/${personalId}/biometria`);
}

export async function revocarBiometria(personalId: number, motivo: string): Promise<BiometriaDetalleDTO> {
  return api.post(`/personal/${personalId}/biometria/revocar`, { texto: motivo });
}

export interface PersonalRequest {
  primerNombre: string;
  segundoNombre?: string;
  primerApellido: string;
  segundoApellido?: string;
  tipoDocumento: string;
  numeroDocumento: string;
  email: string;
  telefono: string;
  fechaNacimiento: string;
  direccion: string;
  arl: string;
  bancoId: number;
  tipoCuentaBancariaId: number;
  numeroCuenta: string;
  tipoPersonalId: number;
  cargoId: number;
  plantaId: number;
  areaId: number;
  turnoId?: number;
  tallaCamisa?: string;
  tallaPantalon?: string;
  tallaCalzado?: string;
  /** Solo al crear: contraseña de acceso a la app. */
  password?: string;
}

export async function fetchPersonal(): Promise<PersonalResponse[]> {
  return api.get("/personal");
}

export async function fetchPersonalPorTipo(tipoPersonalId: number): Promise<PersonalResponse[]> {
  return api.get(`/personal?tipo=${tipoPersonalId}`);
}

export async function fetchPersonalById(id: number): Promise<PersonalResponse> {
  return api.get(`/personal/${id}`);
}

export async function crearPersonal(data: PersonalRequest): Promise<PersonalResponse> {
  return api.post("/personal", data);
}

export async function actualizarPersonal(id: number, data: PersonalRequest): Promise<PersonalResponse> {
  return api.put(`/personal/${id}`, data);
}

export async function desactivarPersonal(id: number): Promise<void> {
  return api.patch(`/personal/${id}/desactivar`, {});
}

export async function asignarPasswordPersonal(id: number, password: string): Promise<void> {
  return api.put(`/personal/${id}/password`, { password });
}

// ─── Asistencia ─────────────────────────────────────────────────────────────

export type EstadoAsistencia = "EN_TURNO" | "EN_DESCANSO" | "FINALIZADO";

export interface AsistenciaDTO {
  id: number;
  personalId: number;
  nombrePersonal: string;
  documento: string;
  plantaNombre: string;
  areaNombre: string | null;
  turnoNombre: string | null;
  fecha: string;
  estado: EstadoAsistencia;
  horaEntrada: string;
  horaSalida: string | null;
  inicioProgramado: string | null;
  finProgramado: string | null;
  minutosDescanso: number;
  minutosTarde: number;
  minutosTrabajados: number;
  minutosExtra: number;
  /** Enlaces temporales (60 min) a las fotos tomadas por la encargada. */
  fotoEntradaUrl: string | null;
  fotoSalidaUrl: string | null;
  entradaRegistradaPor: string | null;
  salidaRegistradaPor: string | null;
  cierreAutomatico: boolean;
  corregida: boolean;
  notaCorreccion: string | null;
  /** Verificación facial de cada foto; null si es anterior a la verificación. */
  verificacionEntrada: EstadoVerificacion | null;
  verificacionSalida: EstadoVerificacion | null;
  ubicacionEntrada: EstadoUbicacion | null;
  ubicacionSalida: EstadoUbicacion | null;
}

export interface AusenteDTO {
  personalId: number;
  nombrePersonal: string;
  documento: string;
  plantaNombre: string;
  areaNombre: string | null;
  turnoNombre: string;
  turnoHoraInicio: string;
}

export interface AsistenciaDiaDTO {
  fecha: string;
  presentes: number;
  enDescanso: number;
  finalizados: number;
  llegaronTarde: number;
  ausentes: number;
  pendientesRevision: number;
  registros: AsistenciaDTO[];
  /** Tenían turno y no marcaron (sin ausencia registrada). */
  listaAusentes: AusenteDTO[];
  /** Ausencias registradas por la encargada, con motivo. */
  ausenciasRegistradas: AusenciaDTO[];
}

export type MotivoAusencia = "INJUSTIFICADA" | "INCAPACIDAD" | "PERMISO" | "VACACIONES" | "CALAMIDAD" | "LICENCIA" | "OTRO";

export const MOTIVOS_AUSENCIA: Record<MotivoAusencia, string> = {
  INJUSTIFICADA: "Falta injustificada",
  INCAPACIDAD: "Incapacidad médica",
  PERMISO: "Permiso",
  VACACIONES: "Vacaciones",
  CALAMIDAD: "Calamidad doméstica",
  LICENCIA: "Licencia",
  OTRO: "Otro",
};

export interface AusenciaDTO {
  id: number;
  personalId: number;
  nombrePersonal: string;
  documento: string;
  plantaNombre: string;
  fecha: string;
  motivo: MotivoAusencia;
  motivoEtiqueta: string;
  detalle: string | null;
  registradaPor: string | null;
  registradaEn: string;
}

export interface ReporteAsistenciaDTO {
  personalId: number;
  nombrePersonal: string;
  documento: string;
  plantaNombre: string | null;
  areaNombre: string | null;
  dias: number;
  minutosTrabajados: number;
  minutosExtra: number;
  retardos: number;
  minutosTarde: number;
  pendientesRevision: number;
  ausencias: number;
  ausenciasPorMotivo: Partial<Record<MotivoAusencia, number>>;
}

export interface CorreccionAsistencia {
  horaEntrada: string;
  horaSalida: string;
  minutosDescanso: number;
  nota: string;
}

function query(params: Record<string, string | number | null | undefined>): string {
  const q = Object.entries(params)
    .filter(([, v]) => v !== null && v !== undefined && v !== "")
    .map(([k, v]) => `${k}=${encodeURIComponent(String(v))}`)
    .join("&");
  return q ? `?${q}` : "";
}

export async function fetchAsistenciaDia(fecha?: string, plantaId?: number | null): Promise<AsistenciaDiaDTO> {
  return api.get(`/asistencia/dia${query({ fecha, plantaId })}`);
}

export async function fetchReporteAsistencia(desde: string, hasta: string, plantaId?: number | null): Promise<ReporteAsistenciaDTO[]> {
  return api.get(`/asistencia/reporte${query({ desde, hasta, plantaId })}`);
}

// ─── Lectores de huella ─────────────────────────────────────────────────

export type ResultadoMarcacionLector = "ENTRADA" | "SALIDA" | "REPETIDA" | "FUERA_DE_ORDEN" | "NO_RECONOCIDA" | "LECTOR_NO_REGISTRADO";
export type EstadoEscuchaLector = "DESACTIVADA" | "SIN_CONFIGURAR" | "CONECTANDO" | "RECONECTANDO" | "CONECTADO" | "DESCONECTADO" | "CLAVE_RECHAZADA";

export interface LectorDTO {
  id: number;
  nombre: string;
  host: string;
  plantaId: number;
  plantaNombre: string;
  activo: boolean;
  ultimoEvento: string | null;
  ultimoSerial: number | null;
}

export interface LectoresDTO {
  escucha: { habilitada: boolean; host: string | null; estado: EstadoEscuchaLector; desde: string | null };
  lectores: LectorDTO[];
  /** Huellas más seguidas que esto se toman como repetidas. */
  minutosEntreMarcaciones: number;
}

export interface LectorRequest {
  nombre: string;
  host: string;
  plantaId: number;
  activo: boolean;
}

export interface MarcacionLectorDTO {
  id: number;
  fechaHora: string;
  lector: string;
  cedula: string;
  personalId: number | null;
  trabajador: string | null;
  metodo: string;
  resultado: ResultadoMarcacionLector;
  nota: string | null;
  asistenciaId: number | null;
}

export interface HuellasDTO {
  /** false: no se puede registrar; motivo dice por qué. */
  disponible: boolean;
  motivo: string | null;
  lector: string | null;
  /** SIN_REGISTRO, REGISTRADO, NO_AUTORIZA o REVOCADO. */
  autorizacion: string;
  dedos: { dedo: number; nombre: string; registrado: boolean; calidad: number | null; fecha: string | null }[];
}

export async function fetchHuellas(personalId: number): Promise<HuellasDTO> {
  return api.get(`/personal/${personalId}/huellas`);
}

/** El lector pide el dedo y hay unos 10 s para ponerlo: la respuesta tarda hasta que termina. */
export async function registrarHuella(personalId: number, dedo: number): Promise<HuellasDTO> {
  return api.post(`/personal/${personalId}/huellas/${dedo}`, {});
}

export async function quitarDelLector(personalId: number): Promise<HuellasDTO> {
  return api.del(`/personal/${personalId}/huellas`);
}

export async function fetchLectores(): Promise<LectoresDTO> {
  return api.get("/asistencia/lectores");
}

/** Corta la conexión con el lector y vuelve a conectar (super administrador). */
export async function reconectarLector(): Promise<LectoresDTO["escucha"]> {
  return api.post("/configuracion/lectores/reconectar", {});
}

/** Configuración: lectores registrados y estado (módulo Configuración). */
export async function fetchLectoresConfig(): Promise<LectoresDTO> {
  return api.get("/configuracion/lectores");
}

/** Solo el super administrador. */
export async function guardarLector(id: number | null, data: LectorRequest): Promise<LectorDTO> {
  return id ? api.put(`/configuracion/lectores/${id}`, data) : api.post("/configuracion/lectores", data);
}

export async function fetchMarcacionesLector(desde: string, hasta: string): Promise<MarcacionLectorDTO[]> {
  return api.get(`/asistencia/lectores/marcaciones${query({ desde, hasta })}`);
}

export async function quitarAusencia(id: number): Promise<void> {
  await api.del(`/asistencia/ausencias/${id}`);
}

/** Mueve trabajadores a otra planta (con el área y, si se elige, el turno de esa planta). */
export async function moverDePlanta(data: { personalIds: number[]; plantaId: number; areaId: number; turnoId?: number | null }): Promise<{ movidos: number }> {
  return api.put("/personal/planta", data);
}

export async function corregirAsistencia(id: number, data: CorreccionAsistencia): Promise<AsistenciaDTO> {
  return api.put(`/asistencia/${id}/correccion`, data);
}

// ─── Verificación facial de las marcaciones ─────────────────────────────────

export type EstadoVerificacion = "PENDIENTE" | "VERIFICADA" | "REVISION" | "SIN_BIOMETRIA" | "APROBADA" | "RECHAZADA";

export interface MarcacionRevisionDTO {
  id: number;
  asistenciaId: number;
  personalId: number;
  nombrePersonal: string;
  documento: string;
  plantaNombre: string;
  tipo: "ENTRADA" | "SALIDA";
  fechaHora: string;
  registradoPor: string | null;
  fotoUrl: string | null;
  fotosReferenciaUrls: string[];
  estado: EstadoVerificacion;
  similitud: number | null;
  motivo: string | null;
  revisadoPor: string | null;
  revisadoEn: string | null;
  notaRevision: string | null;
  revisionAprobada: boolean | null;
  /** Ubicación del celular al marcar; null si la marcación es anterior a la validación. */
  estadoUbicacion: EstadoUbicacion | null;
  distanciaMetros: number | null;
  precisionMetros: number | null;
  motivoUbicacion: string | null;
  latitud: number | null;
  longitud: number | null;
}

export type EstadoUbicacion = "VERIFICADA" | "NO_VERIFICADA";

/** Filtro de la cola de revisión: un estado facial o las novedades de ubicación. */
export type FiltroRevision = EstadoVerificacion | "UBICACION";

export interface ResumenVerificacionDTO {
  habilitada: boolean;
  umbral: number;
  pendientes: number;
  enRevision: number;
  sinBiometria: number;
  ubicacionNoVerificada: number;
}

export async function fetchResumenVerificacion(): Promise<ResumenVerificacionDTO> {
  return api.get("/asistencia/verificacion/resumen");
}

export async function fetchMarcacionesVerificacion(estado: FiltroRevision, plantaId?: number | null): Promise<MarcacionRevisionDTO[]> {
  return api.get(`/asistencia/verificacion${query({ estado, plantaId })}`);
}

export async function revisarMarcacion(id: number, aprobar: boolean, nota?: string): Promise<MarcacionRevisionDTO> {
  return api.post(`/asistencia/verificacion/${id}/revision`, { aprobar, nota: nota || null });
}

// ─── Encargadas de planta ───────────────────────────────────────────────────

export interface EncargadoDTO {
  id: number;
  nombre: string;
  apellido: string;
  email: string;
  plantas: { id: number; nombre: string }[];
  activo: boolean;
}

export interface EncargadoRequest {
  nombre: string;
  apellido: string;
  email: string;
  /** Al menos una. */
  plantaIds: number[];
  /** Solo al crear. */
  password?: string;
}

export async function fetchEncargados(plantaId?: number): Promise<EncargadoDTO[]> {
  return api.get(`/encargados${plantaId ? `?plantaId=${plantaId}` : ""}`);
}

export async function crearEncargado(data: EncargadoRequest): Promise<EncargadoDTO> {
  return api.post("/encargados", data);
}

export async function actualizarEncargado(id: number, data: EncargadoRequest): Promise<EncargadoDTO> {
  return api.put(`/encargados/${id}`, data);
}

export async function toggleEncargado(id: number): Promise<void> {
  return api.patch(`/encargados/${id}/toggle-activo`, {});
}

export async function asignarPasswordEncargado(id: number, password: string): Promise<void> {
  return api.put(`/encargados/${id}/password`, { password });
}

// ─── Plantas, áreas y turnos ────────────────────────────────────────────────

export type DiaSemana =
  | "MONDAY" | "TUESDAY" | "WEDNESDAY" | "THURSDAY" | "FRIDAY" | "SATURDAY" | "SUNDAY";

export interface PlantaDTO {
  id: number;
  nombre: string;
  direccion: string | null;
  latitud: number | null;
  longitud: number | null;
  radioMetros: number;
  activa: boolean;
}

export interface AreaDTO {
  id: number;
  nombre: string;
  plantaId: number;
  plantaNombre: string;
  activa: boolean;
}

export interface TurnoDTO {
  id: number;
  nombre: string;
  horaInicio: string;
  horaFin: string;
  toleranciaMinutos: number;
  nocturno: boolean;
  diasLaborales: DiaSemana[];
  plantaId: number;
  plantaNombre: string;
  activo: boolean;
}

export async function fetchPlantas(soloActivas = false): Promise<PlantaDTO[]> {
  return api.get(`/plantas${soloActivas ? "?activa=true" : ""}`);
}

export async function fetchAreas(plantaId: number): Promise<AreaDTO[]> {
  return api.get(`/plantas/${plantaId}/areas`);
}

export async function fetchTurnos(plantaId: number): Promise<TurnoDTO[]> {
  return api.get(`/plantas/${plantaId}/turnos`);
}

export interface PlantaRequest {
  nombre: string;
  direccion?: string;
  latitud?: number | null;
  longitud?: number | null;
  radioMetros?: number;
}

export interface TurnoRequest {
  nombre: string;
  horaInicio: string;
  horaFin: string;
  toleranciaMinutos?: number;
  plantaId: number;
  diasLaborales: DiaSemana[];
}

export async function crearPlanta(data: PlantaRequest): Promise<PlantaDTO> {
  return api.post("/plantas", data);
}

export async function actualizarPlanta(id: number, data: PlantaRequest): Promise<PlantaDTO> {
  return api.put(`/plantas/${id}`, data);
}

export async function togglePlanta(id: number): Promise<void> {
  return api.patch(`/plantas/${id}/toggle-activa`, {});
}

export async function crearArea(nombre: string, plantaId: number): Promise<AreaDTO> {
  return api.post("/areas", { nombre, plantaId });
}

export async function actualizarArea(id: number, nombre: string, plantaId: number): Promise<AreaDTO> {
  return api.put(`/areas/${id}`, { nombre, plantaId });
}

export async function toggleArea(id: number): Promise<void> {
  return api.patch(`/areas/${id}/toggle-activa`, {});
}

export async function crearTurno(data: TurnoRequest): Promise<TurnoDTO> {
  return api.post("/turnos", data);
}

export async function actualizarTurno(id: number, data: TurnoRequest): Promise<TurnoDTO> {
  return api.put(`/turnos/${id}`, data);
}

export async function toggleTurno(id: number): Promise<void> {
  return api.patch(`/turnos/${id}/toggle-activo`, {});
}

// ─── Bancos ─────────────────────────────────────────────────────────────────

export interface BancoDTO {
  id: number;
  nombre: string;
  descripcion: string | null;
  activo: boolean;
}

export async function fetchBancos(): Promise<BancoDTO[]> {
  return api.get("/bancos");
}

// ─── Tipos Cuenta ────────────────────────────────────────────────────────────

export interface TipoCuentaDTO {
  id: number;
  nombre: string;
  descripcion: string | null;
  activo: boolean;
}

export async function fetchTiposCuenta(): Promise<TipoCuentaDTO[]> {
  return api.get("/tipos-cuenta-bancaria");
}

// ─── Roles ──────────────────────────────────────────────────────────────────

export interface RolDTO {
  id: number;
  nombre: string;
  descripcion: string | null;
  activo: boolean;
}

export async function fetchRoles(): Promise<RolDTO[]> {
  return api.get("/roles");
}

// ─── Finanzas: compras de la empresa ──────────────────────────────────────

export type EstadoCompra = "APROBADA" | "POR_APROBAR" | "RECHAZADA" | "ANULADA";
export type EstadoPago = "PENDIENTE" | "ABONADA" | "PAGADA";
export type FormaPago = "TRANSFERENCIA" | "EFECTIVO" | "TARJETA" | "CREDITO";

export const FORMAS_PAGO: Record<FormaPago, string> = {
  TRANSFERENCIA: "Transferencia",
  EFECTIVO: "Efectivo",
  TARJETA: "Tarjeta",
  CREDITO: "Crédito con el proveedor",
};

export interface CompraDTO {
  id: number;
  fechaCompra: string;
  proveedorId: number;
  proveedorNombre: string;
  plantaId: number | null;
  plantaNombre: string | null;
  categoriaId: number;
  categoriaNombre: string;
  descripcion: string;
  numeroFactura: string | null;
  subtotal: number;
  iva: number;
  /** Total de la factura (subtotal + IVA). */
  total: number;
  /** null con varias tarifas o en compras anteriores. */
  ivaPorcentaje: number | null;
  tramosIva: TramoIva[];
  retencionPorcentaje: number;
  retencion: number;
  /** Total menos retención: lo que se le paga al proveedor. */
  totalAPagar: number;
  pagado: number;
  saldo: number;
  fechaVencimiento: string | null;
  formaPago: FormaPago;
  estado: EstadoCompra;
  estadoPago: EstadoPago;
  vencida: boolean;
  motivoRechazo: string | null;
  registradaPor: string | null;
  aprobadaPor: string | null;
  aprobadaEn: string | null;
  creadaEn: string | null;
}

export interface CompraRequest {
  fechaCompra: string;
  proveedorId: number;
  plantaId: number | null;
  categoriaId: number;
  descripcion: string;
  numeroFactura: string | null;
  /** Valor de la factura con tarifa única (se ignora si hay tramosIva). */
  valor: number | null;
  /** true: el valor ya incluye el IVA. */
  ivaIncluido: boolean;
  ivaPorcentaje: number | null;
  /** Facturas con varias tarifas. */
  tramosIva: TramoIva[] | null;
  retencionPorcentaje: number | null;
  fechaVencimiento: string | null;
  formaPago: FormaPago;
}

export interface TramoIva {
  base: number;
  porcentaje: number;
}

export interface CompraDetalleDTO {
  compra: CompraDTO;
  soportes: { id: number; nombre: string | null; tipoContenido: string | null; url: string | null; subidoEn: string }[];
  pagos: {
    id: number; fecha: string; valor: number; formaPago: FormaPago; referencia: string | null;
    comprobanteUrl: string | null; registradoPor: string | null; registradoEn: string; eliminado: boolean;
  }[];
  eventos: { tipo: string; detalle: string | null; usuario: string | null; fecha: string }[];
}

export interface PagoRequest {
  fecha: string;
  valor: number;
  formaPago: FormaPago;
  referencia: string | null;
}

export interface GrupoFinanzas { nombre: string; total: number; compras: number }

export interface ResumenFinanzasDTO {
  desde: string;
  hasta: string;
  gastado: number;
  comprasAprobadas: number;
  porAprobar: number;
  montoPorAprobar: number;
  porPagar: number;
  vencido: number;
  venceEstaSemana: number;
  ultimosMeses: GrupoFinanzas[];
  porPlanta: GrupoFinanzas[];
  porCategoria: GrupoFinanzas[];
  porProveedor: GrupoFinanzas[];
  /** gastado = gastoCompras + gastoNomina (nómina pagada en el rango). */
  gastoCompras: number;
  gastoNomina: number;
  pagosNomina: number;
  /** Promedio por mes de los últimos 6 meses (compras + nómina). */
  promedioMensual: number;
}

export interface ProveedorDTO {
  id: number | null;
  nombre: string;
  nit: string | null;
  telefono: string | null;
  email: string | null;
  banco: string | null;
  numeroCuenta: string | null;
  activo: boolean | null;
}

export interface CategoriaGastoDTO { id: number | null; nombre: string; activa: boolean | null }

export interface FiltrosCompras {
  desde: string;
  hasta: string;
  plantaId?: number | null;
  categoriaId?: number | null;
  proveedorId?: number | null;
  estado?: EstadoCompra | null;
  estadoPago?: EstadoPago | null;
  q?: string | null;
}

/** Multipart con una parte "datos" en JSON y archivos opcionales. */
function formConDatos(datos: unknown, archivos: Record<string, File[]>): FormData {
  const fd = new FormData();
  fd.append("datos", new Blob([JSON.stringify(datos)], { type: "application/json" }));
  for (const [campo, lista] of Object.entries(archivos)) lista.forEach((f) => fd.append(campo, f));
  return fd;
}

export async function fetchCompras(f: FiltrosCompras): Promise<CompraDTO[]> {
  return api.get(`/finanzas/compras${query({ ...f })}`);
}

export async function fetchComprasPorAprobar(): Promise<CompraDTO[]> {
  return api.get("/finanzas/compras/por-aprobar");
}

export async function fetchComprasPorPagar(): Promise<CompraDTO[]> {
  return api.get("/finanzas/compras/por-pagar");
}

export async function fetchCompraDetalle(id: number): Promise<CompraDetalleDTO> {
  return api.get(`/finanzas/compras/${id}`);
}

export async function registrarCompra(datos: CompraRequest, soportes: File[]): Promise<CompraDTO> {
  return yAvisar("compras", requestMultipart("/finanzas/compras", "POST", formConDatos(datos, { soportes })));
}

export async function editarCompra(id: number, datos: CompraRequest): Promise<CompraDTO> {
  return yAvisar("compras", api.put(`/finanzas/compras/${id}`, datos));
}

export async function reenviarCompra(id: number, datos: CompraRequest): Promise<CompraDTO> {
  return yAvisar("compras", api.put(`/finanzas/compras/${id}/reenviar`, datos));
}

export async function agregarSoportesCompra(id: number, soportes: File[]): Promise<CompraDTO> {
  const fd = new FormData();
  soportes.forEach((f) => fd.append("soportes", f));
  return requestMultipart(`/finanzas/compras/${id}/soportes`, "POST", fd);
}

export async function aprobarCompra(id: number): Promise<CompraDTO> {
  return yAvisar("compras", api.post(`/finanzas/compras/${id}/aprobar`, {}));
}

export async function rechazarCompra(id: number, motivo: string): Promise<CompraDTO> {
  return yAvisar("compras", api.post(`/finanzas/compras/${id}/rechazar`, { motivo }));
}

export async function anularCompra(id: number, motivo: string): Promise<CompraDTO> {
  return yAvisar("compras", api.post(`/finanzas/compras/${id}/anular`, { motivo }));
}

export async function registrarPagoCompra(id: number, datos: PagoRequest, comprobante: File | null): Promise<CompraDTO> {
  return requestMultipart(`/finanzas/compras/${id}/pagos`, "POST", formConDatos(datos, { comprobante: comprobante ? [comprobante] : [] }));
}

export async function eliminarPagoCompra(pagoId: number): Promise<CompraDTO> {
  return api.del(`/finanzas/pagos/${pagoId}`);
}

export async function fetchResumenFinanzas(desde: string, hasta: string, plantaId?: number | null): Promise<ResumenFinanzasDTO> {
  return api.get(`/finanzas/resumen${query({ desde, hasta, plantaId })}`);
}

export async function fetchProveedores(): Promise<ProveedorDTO[]> {
  return api.get("/finanzas/proveedores");
}

export async function guardarProveedor(p: ProveedorDTO): Promise<ProveedorDTO> {
  return p.id ? api.put(`/finanzas/proveedores/${p.id}`, p) : api.post("/finanzas/proveedores", p);
}

export async function fetchCategoriasGasto(): Promise<CategoriaGastoDTO[]> {
  return api.get("/finanzas/categorias");
}

export async function guardarCategoriaGasto(c: CategoriaGastoDTO): Promise<CategoriaGastoDTO> {
  return c.id ? api.put(`/finanzas/categorias/${c.id}`, c) : api.post("/finanzas/categorias", c);
}

export async function fetchConfigFinanzas(): Promise<{ topeAprobacion: number }> {
  return api.get("/finanzas/config");
}

export async function guardarConfigFinanzas(topeAprobacion: number): Promise<{ topeAprobacion: number }> {
  return api.put("/finanzas/config", { topeAprobacion });
}

/** Rol del usuario del panel (solo para mostrar u ocultar botones: el backend es quien valida). */
export function rolActual(): string | null {
  if (typeof window === "undefined") return null;
  try {
    return JSON.parse(localStorage.getItem("user") || "{}").rol ?? null;
  } catch {
    return null;
  }
}

export const esSuperAdmin = () => rolActual() === "SUPER_ADMIN";

export function formatoPesos(v: number | null | undefined): string {
  return new Intl.NumberFormat("es-CO", { style: "currency", currency: "COP", maximumFractionDigits: 0 }).format(v ?? 0);
}

// ─── Multipart ─────────────────────────────────────────────────────────────

function requestMultipart(path: string, method: string, formData: FormData) {
  return seguir(method, path, hacerMultipart(path, method, formData));
}

async function hacerMultipart(path: string, method: string, formData: FormData) {
  const headers: Record<string, string> = {};
  const t = getToken();
  if (t) {
    headers["Authorization"] = `Bearer ${t}`;
  }
  const res = await fetch(`${API_BASE}${path}`, { method, headers, body: formData });

  if (res.status === 401) {
    sesionExpirada();
    throw new Error("Sesión expirada");
  }
  if (res.ok) renovarSiHaceFalta();

  if (res.status === 204) return null;

  const text = await res.text();
  if (!text) {
    if (!res.ok) {
      throw new Error(
        res.status === 403 ? "No tienes permisos para esta acción" :
        res.status === 413 ? "El archivo es demasiado grande (máximo 10 MB)" :
        `Error ${res.status}`,
      );
    }
    return null;
  }

  const data = JSON.parse(text);
  if (!res.ok) {
    throw new Error(data.message || data.error || `Error ${res.status}`);
  }

  return data;
}

// ─── Contratos ──────────────────────────────────────────────────────────────

export type EtapaContrato = "SOLICITUD" | "COTIZACION" | "EN_EJECUCION" | "FINALIZADO" | "FACTURADO" | "CANCELADO";
export type TipoDocumentoContrato =
  | "SOLICITUD" | "COTIZACION" | "ORDEN_COMPRA" | "ACTA_FINALIZACION" | "FACTURA" | "OTRO";
export type TipoEventoContrato = "CREADO" | "CAMBIO_ETAPA" | "DOCUMENTO" | "COMENTARIO" | "EDITADO" | "CANCELADO";

export interface ClienteDTO {
  id: number;
  nombre: string;
  nit: string | null;
  contactoNombre: string | null;
  contactoEmail: string | null;
  contactoTelefono: string | null;
  correoFacturacion: string | null;
  dominiosCorreo: string | null;
  patronReferencia: string | null;
  activo: boolean;
  contratosActivos: number;
}

export interface ClienteRequest {
  nombre: string;
  nit?: string;
  contactoNombre?: string;
  contactoEmail?: string;
  contactoTelefono?: string;
  correoFacturacion?: string;
  dominiosCorreo?: string;
  patronReferencia?: string;
}

export interface ContratoResumenDTO {
  id: number;
  /** Orden de compra, o la solicitud del cliente si aún no hay orden. */
  identificador: string;
  numeroOrdenCompra: string | null;
  clienteId: number;
  clienteNombre: string;
  titulo: string;
  referenciaCliente: string | null;
  responsable: string | null;
  plantaNombre: string | null;
  etapa: EtapaContrato;
  fechaSolicitud: string;
  fechaEtapaActual: string;
  fechaFinEstimada: string | null;
  diasEnEtapa: number;
  alerta: string | null;
  /** Último valor cotizado con IVA (null si aún no se cotiza). */
  valorTotal: number | null;
  /** Valor total de la orden de compra (null si aún no hay orden). */
  ordenTotal: number | null;
  /** Valor total facturado (null si aún no se factura). */
  facturaTotal: number | null;
}

export interface ContratosTableroDTO {
  porEtapa: Record<EtapaContrato, number>;
  finalizadosEsteMes: number;
  conAlerta: number;
  contratos: ContratoResumenDTO[];
}

export interface DocumentoContratoDTO {
  id: number;
  tipo: TipoDocumentoContrato;
  version: number;
  numero: string | null;
  nombreArchivo: string;
  tamanoBytes: number | null;
  nota: string | null;
  subidoPor: string;
  subidoEn: string;
  url: string | null;
}

export interface EventoContratoDTO {
  id: number;
  tipo: TipoEventoContrato;
  descripcion: string;
  etapaAnterior: EtapaContrato | null;
  etapaNueva: EtapaContrato | null;
  documentoId: number | null;
  usuarioEmail: string;
  usuarioNombre: string | null;
  fecha: string;
}

export interface ContratoDetalleDTO {
  id: number;
  identificador: string;
  cliente: ClienteDTO;
  referenciaCliente: string | null;
  titulo: string;
  descripcion: string | null;
  responsable: string | null;
  etapa: EtapaContrato;
  fechaSolicitud: string;
  fechaEtapaActual: string;
  fechaFinEstimada: string | null;
  plantaId: number | null;
  plantaNombre: string | null;
  numeroOrdenCompra: string | null;
  fechaOrden: string | null;
  sitioEntrega: string | null;
  solicitadoPor: string | null;
  comprador: string | null;
  centroCosto: string | null;
  // Valor cotizado (null hasta pasar a cotización)
  valorSubtotal: number | null;
  ivaPorcentaje: number | null;
  valorIva: number | null;
  valorTotal: number | null;
  ordenSubtotal: number | null;
  ordenIvaPorcentaje: number | null;
  ordenIva: number | null;
  ordenTotal: number | null;
  facturaSubtotal: number | null;
  facturaIvaPorcentaje: number | null;
  facturaIva: number | null;
  facturaTotal: number | null;
  facturaVence: string | null;
  motivoCancelacion: string | null;
  creadoPor: string | null;
  /** Enlace al correo de Gmail del que se creó la solicitud (null si se registró a mano). */
  enlaceCorreo: string | null;
  siguienteEtapa: EtapaContrato | null;
  documentoParaAvanzar: TipoDocumentoContrato | null;
  documentos: DocumentoContratoDTO[];
  eventos: EventoContratoDTO[];
}

export interface ContratoRequest {
  clienteId: number;
  /** N.° de solicitud del cliente (p. ej. SCN 5540). */
  referenciaCliente?: string;
  titulo: string;
  descripcion?: string;
  responsable?: string;
  fechaSolicitud?: string;
  /** Fecha de entrega pactada. */
  fechaFinEstimada?: string | null;
  plantaId?: number | null;
  numeroOrdenCompra?: string;
  fechaOrden?: string | null;
  sitioEntrega?: string;
  solicitadoPor?: string;
  comprador?: string;
  centroCosto?: string;
}

/** Datos de la orden de compra al pasar a ejecución. */
export interface DatosOrdenCompra {
  fechaOrden?: string;
  fechaEntrega?: string;
  sitioEntrega?: string;
  plantaId?: number | null;
  solicitadoPor?: string;
  comprador?: string;
  centroCosto?: string;
}

export async function fetchClientes(): Promise<ClienteDTO[]> {
  return api.get("/clientes");
}

export async function crearCliente(data: ClienteRequest): Promise<ClienteDTO> {
  return api.post("/clientes", data);
}

export async function actualizarCliente(id: number, data: ClienteRequest): Promise<ClienteDTO> {
  return api.put(`/clientes/${id}`, data);
}

export async function toggleCliente(id: number): Promise<void> {
  return api.patch(`/clientes/${id}/toggle-activo`, {});
}

export async function fetchContratos(filtros: { etapa?: EtapaContrato | null; clienteId?: number | null; q?: string } = {}): Promise<ContratosTableroDTO> {
  return api.get(`/contratos${query({ etapa: filtros.etapa, clienteId: filtros.clienteId, q: filtros.q })}`);
}

export async function fetchContrato(id: number): Promise<ContratoDetalleDTO> {
  return api.get(`/contratos/${id}`);
}

export async function crearContrato(data: ContratoRequest, archivo: File, numero?: string): Promise<ContratoDetalleDTO> {
  const fd = new FormData();
  fd.append("contrato", new Blob([JSON.stringify(data)], { type: "application/json" }));
  fd.append("archivo", archivo);
  return requestMultipart(`/contratos${query({ numero })}`, "POST", fd);
}

export async function actualizarContrato(id: number, data: ContratoRequest): Promise<ContratoDetalleDTO> {
  return api.put(`/contratos/${id}`, data);
}

/** Precio de la cotización: subtotal antes de IVA y % de IVA; el servidor calcula IVA y total. */
export type ValorCotizacion = { subtotal: number; ivaPorcentaje: number };

export async function avanzarContrato(
  id: number, archivo: File, numero?: string, nota?: string, orden?: DatosOrdenCompra, valor?: ValorCotizacion,
  facturaVence?: string,
): Promise<ContratoDetalleDTO> {
  const fd = new FormData();
  fd.append("archivo", archivo);
  return requestMultipart(`/contratos/${id}/avanzar${query({ numero, nota, ...orden, ...valor, facturaVence })}`, "POST", fd);
}

/** Datos leídos de una cotización u orden de compra en PDF (no se guarda nada). */
export interface LecturaDocumento {
  leido: boolean;
  numero: string | null;
  fecha: string | null;
  fechaEntrega: string | null;
  sitioEntrega: string | null;
  plantaId: number | null;
  plantaNombre: string | null;
  solicitadoPor: string | null;
  comprador: string | null;
  centroCosto: string | null;
  referenciaCliente: string | null;
  subtotal: number | null;
  ivaPorcentaje: number | null;
  total: number | null;
}

export async function leerDocumentoContrato(tipo: "COTIZACION" | "ORDEN_COMPRA", archivo: File): Promise<LecturaDocumento> {
  const fd = new FormData();
  fd.append("archivo", archivo);
  return requestMultipart(`/contratos/leer-documento${query({ tipo })}`, "POST", fd);
}

export async function subirDocumentoContrato(
  id: number, tipo: TipoDocumentoContrato, archivo: File, numero?: string, nota?: string, valor?: ValorCotizacion,
): Promise<ContratoDetalleDTO> {
  const fd = new FormData();
  fd.append("archivo", archivo);
  return requestMultipart(`/contratos/${id}/documentos${query({ tipo, numero, nota, ...valor })}`, "POST", fd);
}

export async function comentarContrato(id: number, texto: string): Promise<ContratoDetalleDTO> {
  return api.post(`/contratos/${id}/comentarios`, { texto });
}

export async function cancelarContrato(id: number, motivo: string): Promise<ContratoDetalleDTO> {
  return api.post(`/contratos/${id}/cancelar`, { texto: motivo });
}

// ─── Correo de la empresa: alertas de solicitudes de clientes ────────────────

export interface ConexionCorreoDTO {
  /** El servidor tiene credenciales de Google y llave de cifrado. */
  configurado: boolean;
  conectado: boolean;
  correo: string | null;
  estado: "CONECTADO" | "REQUIERE_RECONECTAR" | null;
  ultimaRevision: string | null;
  ultimoError: string | null;
  iaClasificacion: boolean;
  iaExtraccion: boolean;
}

export type EstadoAlertaCorreo = "NUEVA" | "CONVERTIDA" | "DESCARTADA" | "ATENDIDA";
export type IntencionCorreo =
  | "SOLICITUD_NUEVA" | "SEGUIMIENTO" | "ORDEN_COMPRA" | "APROBACION_COTIZACION" | "FACTURA_PAGO" | "NINGUNA";

export interface AdjuntoCorreo {
  attachmentId: string;
  nombre: string;
  tipo: string;
  tamano: number;
}

/** Datos que la IA sacó del correo para prellenar la solicitud (todos opcionales). */
export interface PrellenadoCorreo {
  titulo?: string | null;
  descripcion?: string | null;
  sitio?: string | null;
  fechaRequerida?: string | null;
  plazoCotizar?: string | null;
  contacto?: string | null;
  referencia?: string | null;
  valor?: number | null;
  validez?: string | null;
  /** Planta elegida por la IA de la lista de plantas activas. */
  planta?: string | null;
  plantaId?: number | null;
}

export interface AlertaCorreoDTO {
  id: number;
  clienteId: number | null;
  clienteNombre: string | null;
  remitente: string;
  asunto: string | null;
  fecha: string;
  extracto: string | null;
  adjuntos: AdjuntoCorreo[];
  referencia: string | null;
  motivo: "DOMINIO" | "ETIQUETA";
  contratoId: number | null;
  contratoIdentificador: string | null;
  estado: EstadoAlertaCorreo;
  intencion: IntencionCorreo | null;
  confianza: number | null;
  urgencia: number | null;
  requiereRevision: boolean;
  prellenado: PrellenadoCorreo | null;
  enlaceGmail: string;
}

export async function fetchConexionCorreo(): Promise<ConexionCorreoDTO> {
  return api.get("/correo/conexion");
}

export async function autorizarCorreo(): Promise<{ url: string }> {
  return api.get("/correo/conexion/autorizar");
}

export async function desconectarCorreo(): Promise<void> {
  await api.del("/correo/conexion");
}

export async function revisarCorreo(): Promise<{ revisados: number; alertas: number }> {
  return yAvisar("correos", api.post("/correo/revisar", {}));
}

export async function fetchAlertasCorreo(estado?: EstadoAlertaCorreo | null): Promise<AlertaCorreoDTO[]> {
  return api.get(`/correo/alertas${query({ estado: estado ?? undefined })}`);
}

export async function fetchResumenAlertas(): Promise<{ nuevas: number }> {
  return api.get("/correo/alertas/resumen");
}

export async function descartarAlerta(id: number, motivo?: string): Promise<AlertaCorreoDTO> {
  return yAvisar("correos", api.post(`/correo/alertas/${id}/descartar`, { motivo: motivo || null }));
}

/** Prellena con IA la solicitud de una alerta que no se prellenó al llegar. Si no se puede, devuelve la alerta igual. */
export async function prellenarAlerta(id: number): Promise<AlertaCorreoDTO> {
  return api.post(`/correo/alertas/${id}/prellenar`, {});
}

export async function marcarAlertaAtendida(id: number): Promise<AlertaCorreoDTO> {
  return yAvisar("correos", api.post(`/correo/alertas/${id}/atendida`, {}));
}

export async function convertirAlerta(id: number, data: ContratoRequest): Promise<AlertaCorreoDTO> {
  return yAvisar("correos", api.post(`/correo/alertas/${id}/convertir`, data));
}

// ─── Configuración: empresa, marca y cargos ─────────────────────────────────

export interface EmpresaDTO {
  razonSocial: string;
  nit: string | null;
  nombreComercial: string;
  direccion: string | null;
  ciudad: string | null;
  telefono: string | null;
  correo: string | null;
  sitioWeb: string | null;
  representanteNombre: string | null;
  representanteTipoDocumento: string | null;
  representanteDocumento: string | null;
  representanteCargo: string | null;
  colorPrimario: string;
  colorBarra: string;
  logoVersion: number | null;
}

export type EmpresaRequest = Omit<EmpresaDTO, "logoVersion">;

export async function fetchEmpresa(): Promise<EmpresaDTO> {
  return api.get("/configuracion/empresa");
}

export async function guardarEmpresa(data: EmpresaRequest): Promise<EmpresaDTO> {
  return api.put("/configuracion/empresa", data);
}

export async function subirLogoEmpresa(archivo: File): Promise<EmpresaDTO> {
  const fd = new FormData();
  fd.append("archivo", archivo);
  return requestMultipart("/configuracion/empresa/logo", "POST", fd);
}

export async function quitarLogoEmpresa(): Promise<EmpresaDTO> {
  return api.del("/configuracion/empresa/logo");
}

export interface CargoDTO {
  id: number;
  nombre: string;
  descripcion: string | null;
  activo: boolean;
  trabajadores: number;
}

export async function fetchCargos(): Promise<CargoDTO[]> {
  return api.get("/configuracion/cargos");
}

export async function crearCargo(data: { nombre: string; descripcion?: string }): Promise<CargoDTO> {
  return api.post("/configuracion/cargos", data);
}

export async function actualizarCargo(id: number, data: { nombre: string; descripcion?: string }): Promise<CargoDTO> {
  return api.put(`/configuracion/cargos/${id}`, data);
}

export async function cambiarActivoCargo(id: number): Promise<CargoDTO> {
  return api.patch(`/configuracion/cargos/${id}/activo`, {});
}

/** Tipo de personal (catálogo configurable; mismo formato que los cargos). */
export type TipoPersonalDTO = CargoDTO;

export async function fetchTiposPersonal(): Promise<TipoPersonalDTO[]> {
  return api.get("/configuracion/tipos-personal");
}

export async function crearTipoPersonal(data: { nombre: string; descripcion?: string }): Promise<TipoPersonalDTO> {
  return api.post("/configuracion/tipos-personal", data);
}

export async function actualizarTipoPersonal(id: number, data: { nombre: string; descripcion?: string }): Promise<TipoPersonalDTO> {
  return api.put(`/configuracion/tipos-personal/${id}`, data);
}

export async function cambiarActivoTipoPersonal(id: number): Promise<TipoPersonalDTO> {
  return api.patch(`/configuracion/tipos-personal/${id}/activo`, {});
}

// ─── Permisos por módulo (perfiles de acceso) ────────────────────────────────

export type ModuloPanel = "ASISTENCIA" | "TRABAJADORES" | "PLANTAS" | "PROGRAMACION" | "CONTRATOS" | "FINANZAS" | "NOMINA" | "CONFIGURACION";

export const MODULOS: { valor: ModuloPanel; texto: string }[] = [
  { valor: "ASISTENCIA", texto: "Asistencia" },
  { valor: "TRABAJADORES", texto: "Trabajadores" },
  { valor: "PLANTAS", texto: "Plantas" },
  { valor: "PROGRAMACION", texto: "Programación" },
  { valor: "CONTRATOS", texto: "Contratos" },
  { valor: "FINANZAS", texto: "Finanzas" },
  { valor: "NOMINA", texto: "Nómina" },
  { valor: "CONFIGURACION", texto: "Configuración" },
];

export interface PermisosCuenta {
  superAdmin: boolean;
  perfil: string | null;
  modulos: ModuloPanel[];
}

export async function fetchPermisosCuenta(): Promise<PermisosCuenta> {
  return api.get("/cuenta/permisos");
}

export interface PerfilAccesoDTO {
  id: number;
  nombre: string;
  descripcion: string | null;
  activo: boolean;
  modulos: ModuloPanel[];
  personas: number;
}

export interface PerfilAccesoRequest {
  nombre: string;
  descripcion?: string;
  modulos: ModuloPanel[];
}

export async function fetchPerfilesAcceso(): Promise<PerfilAccesoDTO[]> {
  return api.get("/configuracion/permisos/perfiles");
}

export async function crearPerfilAcceso(data: PerfilAccesoRequest): Promise<PerfilAccesoDTO> {
  return api.post("/configuracion/permisos/perfiles", data);
}

export async function actualizarPerfilAcceso(id: number, data: PerfilAccesoRequest): Promise<PerfilAccesoDTO> {
  return api.put(`/configuracion/permisos/perfiles/${id}`, data);
}

export async function cambiarActivoPerfilAcceso(id: number): Promise<PerfilAccesoDTO> {
  return api.patch(`/configuracion/permisos/perfiles/${id}/activo`, {});
}

export interface PersonaAccesoDTO {
  personalId: number;
  nombre: string;
  cargo: string | null;
  correo: string;
  superAdmin: boolean;
  perfilId: number | null;
  perfilNombre: string | null;
  usuarioActivo: boolean;
}

export async function fetchPersonasAcceso(): Promise<PersonaAccesoDTO[]> {
  return api.get("/configuracion/permisos/personas");
}

export async function asignarPerfilAcceso(personalId: number, perfilId: number | null): Promise<PersonaAccesoDTO> {
  return api.put(`/configuracion/permisos/personas/${personalId}`, { perfilId });
}

/** Personal para listas de selección: solo id, nombre y cargo (sin datos personales ni bancarios). */
export interface OpcionPersonal {
  id: number;
  nombre: string;
  cargo: string | null;
}

export async function fetchPersonalOpciones(tipoPersonalId?: number): Promise<OpcionPersonal[]> {
  return api.get(`/personal/opciones${tipoPersonalId ? `?tipo=${tipoPersonalId}` : ""}`);
}

// ─── Balance general y cobros a clientes ─────────────────────────────────────

export interface BalanceDTO {
  desde: string;
  hasta: string;
  ingresos: number;
  gastos: number;
  resultado: number;
  /** Saldo inicial + ingresos − gastos desde la fecha del saldo inicial hasta hoy. */
  caja: number;
  saldoInicial: number | null;
  fechaSaldoInicial: string | null;
  porCobrar: number;
  cobrarVencido: number;
  porPagar: number;
  pagarVencido: number;
  meses: { mes: string; ingresos: number; gastos: number }[];
  ingresosPorCliente: { nombre: string; valor: number }[];
  gastosPorCategoria: { nombre: string; valor: number }[];
  movimientos: { fecha: string; tipo: "INGRESO" | "GASTO"; origen: string; descripcion: string | null; tercero: string | null; categoria: string | null; valor: number }[];
}

export interface PorCobrarDTO {
  contratoId: number;
  numeroOrden: string | null;
  titulo: string;
  cliente: string | null;
  facturado: number;
  cobrado: number;
  saldo: number;
  vence: string | null;
  vencido: boolean;
}

export interface CobroDTO {
  id: number;
  contratoId: number;
  fecha: string;
  valor: number;
  formaPago: FormaPago;
  referencia: string | null;
  comprobanteUrl: string | null;
  registradoPor: string | null;
  registradoEn: string;
  eliminado: boolean;
}

export async function fetchBalance(desde: string, hasta: string): Promise<BalanceDTO> {
  return api.get(`/finanzas/balance${query({ desde, hasta })}`);
}

export async function fetchPorCobrar(): Promise<PorCobrarDTO[]> {
  return api.get("/finanzas/por-cobrar");
}

export async function fetchCobrosContrato(contratoId: number): Promise<CobroDTO[]> {
  return api.get(`/finanzas/contratos/${contratoId}/cobros`);
}

export async function registrarCobro(contratoId: number, datos: PagoRequest, comprobante: File | null): Promise<CobroDTO> {
  return requestMultipart(`/finanzas/contratos/${contratoId}/cobros`, "POST", formConDatos(datos, { comprobante: comprobante ? [comprobante] : [] }));
}

export async function anularCobro(cobroId: number): Promise<CobroDTO> {
  return api.del(`/finanzas/cobros/${cobroId}`);
}

export async function fijarSaldoInicial(saldo: number, fecha: string): Promise<BalanceDTO> {
  return api.put("/finanzas/saldo-inicial", { saldo, fecha });
}

// ─── Nómina ─────────────────────────────────────────────────────────────────

export type FormaPagoNomina = "SALARIO" | "DIA" | "HORA";
export type EstadoNomina = "BORRADOR" | "APROBADA" | "PAGADA";
export type TipoNovedad = "BONIFICACION" | "DESCUENTO";

export const FORMAS_PAGO_NOMINA: { valor: FormaPagoNomina; texto: string; valorTexto: string }[] = [
  { valor: "SALARIO", texto: "Salario mensual", valorTexto: "Salario mensual" },
  { valor: "DIA", texto: "Por día", valorTexto: "Valor del día" },
  { valor: "HORA", texto: "Por hora", valorTexto: "Valor de la hora" },
];

/** Minutos del periodo por tipo: ordinarios/extra, diurnos/nocturnos, normales/dominicales o festivos. */
export interface MinutosNomina {
  ordDiu: number; ordNoc: number; ordDomDiu: number; ordDomNoc: number;
  extDiu: number; extNoc: number; extDomDiu: number; extDomNoc: number;
}

export interface LiquidacionNominaDTO {
  id: number;
  personalId: number;
  nombre: string;
  documento: string | null;
  cargo: string | null;
  correo: string | null;
  formaPago: FormaPagoNomina;
  valorPago: number;
  valorHoraExtra: number | null;
  valorHora: number;
  diasPeriodo: number;
  diasTrabajados: number;
  ausencias: number;
  minutos: MinutosNomina;
  basico: number; recargos: number; extras: number; auxilio: number;
  bonificaciones: number; descuentos: number; salud: number; pension: number;
  devengado: number; deducciones: number; neto: number;
  novedades: { id: number; tipo: TipoNovedad; concepto: string; valor: number }[];
  dias: { fecha: string; entrada: string; salida: string; minutos: MinutosNomina }[];
  enviadoEn: string | null;
  /** Salario: días del periodo menos faltas sin justificar. Por día u hora: días trabajados. */
  diasPagados: number;
  /** Sin turno asignado: se asumió lunes a sábado y 7 h diarias para las extras. */
  sinTurno: boolean;
  faltas: { fecha: string; justificada: boolean }[];
  /** Días con registros de menos de 15 minutos (no cuentan como jornada). */
  registrosCortos: string[];
  /** Si empezó a trabajar dentro del periodo: su primera jornada (se cuenta desde ahí). */
  inicioLabores: string | null;
}

export interface NominaResumenDTO {
  id: number; desde: string; hasta: string; plantaNombre: string; estado: EstadoNomina; personas: number;
  totalDevengado: number; totalDeducciones: number; totalNeto: number; fechaPago: string | null;
  creadaPor: string | null; creadaEn: string;
}

export interface NominaDetalleDTO {
  id: number; desde: string; hasta: string; plantaId: number | null; plantaNombre: string; estado: EstadoNomina;
  totalDevengado: number; totalDeducciones: number; totalNeto: number;
  creadaPor: string | null; creadaEn: string; aprobadaPor: string | null; aprobadaEn: string | null;
  fechaPago: string | null; pagadaPor: string | null; omitidos: string[]; liquidaciones: LiquidacionNominaDTO[];
}

export interface ConfigNominaDTO {
  jornadaSemanal: number; salarioMinimo: number; auxilioTransporte: number;
  recargoNocturno: number; extraDiurna: number; extraNocturna: number; recargoDominical: number;
  salud: number; pension: number; inicioNoche: string; finNoche: string;
}

export interface PagoTrabajadorDTO {
  personalId: number; nombre: string; documento: string | null; cargo: string | null; planta: string | null;
  tipoPersonal: string | null; formaPago: FormaPagoNomina | null; valorPago: number | null; valorHoraExtra: number | null;
}

export const fetchNominas = (): Promise<NominaResumenDTO[]> => api.get("/nomina");
export const fetchNomina = (id: number): Promise<NominaDetalleDTO> => api.get(`/nomina/${id}`);
export const crearNomina = (desde: string, hasta: string, plantaId: number | null): Promise<NominaDetalleDTO> =>
  api.post("/nomina", { desde, hasta, plantaId });
export const recalcularNomina = (id: number): Promise<NominaDetalleDTO> => api.post(`/nomina/${id}/recalcular`, {});
export const aprobarNomina = (id: number): Promise<NominaDetalleDTO> => api.post(`/nomina/${id}/aprobar`, {});
export const devolverNomina = (id: number): Promise<NominaDetalleDTO> => api.post(`/nomina/${id}/devolver`, {});
export const pagarNomina = (id: number, fechaPago: string): Promise<NominaDetalleDTO> => api.post(`/nomina/${id}/pagar`, { fechaPago });
export const eliminarNomina = (id: number): Promise<void> => api.del(`/nomina/${id}`);
export const agregarNovedadNomina = (liquidacionId: number, tipo: TipoNovedad, concepto: string, valor: number): Promise<NominaDetalleDTO> =>
  api.post(`/nomina/liquidaciones/${liquidacionId}/novedades`, { tipo, concepto, valor });
export const justificarFaltasNomina = (liquidacionId: number, justificadas: string[]): Promise<NominaDetalleDTO> =>
  api.put(`/nomina/liquidaciones/${liquidacionId}/faltas`, { justificadas });
export const eliminarNovedadNomina = (novedadId: number): Promise<NominaDetalleDTO> => api.del(`/nomina/novedades/${novedadId}`);
export const enviarDesprendible = (liquidacionId: number): Promise<void> => api.post(`/nomina/liquidaciones/${liquidacionId}/enviar`, {});
export const fetchConfigNomina = (): Promise<ConfigNominaDTO> => api.get("/nomina/config");
export const guardarConfigNomina = (c: ConfigNominaDTO): Promise<ConfigNominaDTO> => api.put("/nomina/config", c);
export const fetchPagosTrabajadores = (): Promise<PagoTrabajadorDTO[]> => api.get("/nomina/trabajadores");
export const guardarPagoTrabajador = (
  personalId: number, formaPago: FormaPagoNomina | null, valorPago: number | null, valorHoraExtra: number | null,
): Promise<PagoTrabajadorDTO> => api.put(`/nomina/trabajadores/${personalId}`, { formaPago, valorPago, valorHoraExtra });

/** Abre el desprendible (PDF) en una pestaña nueva. La pestaña se abre antes de pedirlo para que el navegador no la bloquee. */
export async function abrirDesprendible(liquidacionId: number): Promise<void> {
  const ventana = typeof window !== "undefined" ? window.open("", "_blank") : null;
  try {
    const res = await fetch(`${API_BASE}/nomina/liquidaciones/${liquidacionId}/desprendible`, {
      headers: getToken() ? { Authorization: `Bearer ${getToken()}` } : {},
    });
    if (!res.ok) {
      const texto = await res.text();
      let msg = `Error ${res.status}`;
      try { msg = JSON.parse(texto).message || msg; } catch { /* sin cuerpo JSON */ }
      throw new Error(msg);
    }
    const url = URL.createObjectURL(await res.blob());
    if (ventana) ventana.location.href = url; else window.open(url, "_blank");
    setTimeout(() => URL.revokeObjectURL(url), 60_000);
  } catch (e) {
    ventana?.close();
    throw e;
  }
}

// ─── Documentos del trabajador ──────────────────────────────────────────────

export type TipoDocumentoPersonal =
  | "CEDULA" | "RUT" | "CERTIFICADO_BANCARIO" | "CONTRATO_FIRMADO" | "FOTO_PERFIL"
  | "AFILIACION_EPS" | "AFILIACION_ARL" | "AFILIACION_PENSION" | "CAJA_COMPENSACION"
  | "EXAMEN_MEDICO" | "CERTIFICADO_ALTURAS" | "HOJA_DE_VIDA";
export type EstadoDocumentoPersonal = "PENDIENTE" | "VERIFICADO" | "RECHAZADO";

export const TIPOS_DOCUMENTO_PERSONAL: { valor: TipoDocumentoPersonal; texto: string; obligatorio: boolean }[] = [
  { valor: "CEDULA", texto: "Cédula", obligatorio: true },
  { valor: "RUT", texto: "RUT", obligatorio: true },
  { valor: "CERTIFICADO_BANCARIO", texto: "Certificado bancario", obligatorio: true },
  { valor: "CONTRATO_FIRMADO", texto: "Contrato firmado", obligatorio: true },
  { valor: "FOTO_PERFIL", texto: "Foto de perfil", obligatorio: false },
  { valor: "AFILIACION_EPS", texto: "Afiliación EPS", obligatorio: false },
  { valor: "AFILIACION_ARL", texto: "Afiliación ARL", obligatorio: false },
  { valor: "AFILIACION_PENSION", texto: "Afiliación a pensión", obligatorio: false },
  { valor: "CAJA_COMPENSACION", texto: "Caja de compensación", obligatorio: false },
  { valor: "EXAMEN_MEDICO", texto: "Examen médico", obligatorio: false },
  { valor: "CERTIFICADO_ALTURAS", texto: "Certificado de alturas", obligatorio: false },
  { valor: "HOJA_DE_VIDA", texto: "Hoja de vida", obligatorio: false },
];

export interface DocumentoPersonalDTO {
  id: number;
  personalId: number;
  tipoDocumentoRequerido: TipoDocumentoPersonal;
  nombreOriginalArchivo: string | null;
  estado: EstadoDocumentoPersonal;
  notaRevision: string | null;
  presignedUrl: string | null;
}

export const fetchDocumentosPersonal = (personalId: number): Promise<DocumentoPersonalDTO[]> =>
  api.get(`/personal/${personalId}/documentos`);

export async function subirDocumentoPersonal(personalId: number, tipo: TipoDocumentoPersonal, archivo: File): Promise<DocumentoPersonalDTO> {
  const fd = new FormData();
  fd.append("file", archivo);
  return requestMultipart(`/personal/${personalId}/documentos${query({ tipo })}`, "POST", fd);
}

export const revisarDocumentoPersonal = (documentoId: number, estado: EstadoDocumentoPersonal, nota?: string): Promise<DocumentoPersonalDTO> =>
  api.patch(`/personal/documentos/${documentoId}/estado${query({ estado, notaRevision: nota })}`, {});

// ─── Programación de asignaciones por planta (itinerarios) ──────────────────

/** Un día de un trabajador. asignada=false: está en su planta fija. */
export interface CeldaSemana {
  fecha: string;
  asignacionId: number | null;
  plantaId: number | null;
  planta: string | null;
  turnoId: number | null;
  turno: string | null;
  horario: string | null;
  nota: string | null;
  asignada: boolean;
  quitada: boolean;
  ausencia: boolean;
  editable: boolean;
}

export interface FilaSemana {
  personalId: number;
  nombre: string;
  documento: string | null;
  cargo: string | null;
  area: string | null;
  plantaFijaId: number | null;
  plantaFija: string | null;
  pendienteDeAviso: boolean;
  tieneCorreo: boolean;
  dias: CeldaSemana[];
}

export interface SemanaDTO {
  lunes: string;
  filas: FilaSemana[];
}

export interface PlantaDiaDTO {
  fecha: string;
  personas: { personalId: number; nombre: string; turno: string | null; horario: string | null; asignada: boolean }[];
}

export interface AsignarRequest {
  personalId: number;
  fechas: string[];
  plantaId: number;
  turnoId: number | null;
  nota: string | null;
}

export interface ResultadoEnvio {
  enviados: number;
  sinCorreo: string[];
  fallidos: string[];
}

export type EstadoServicio = "CUMPLIDO" | "NO_ASISTIO" | "OTRA_PLANTA" | "PENDIENTE";

export interface ServicioDTO {
  fecha: string;
  personalId: number;
  trabajador: string;
  plantaAsignada: string;
  turno: string | null;
  estado: EstadoServicio;
  plantaMarcada: string | null;
  minutosTrabajados: number;
}

export interface FiltrosSemana {
  plantaId?: number | null;
  areaId?: number | null;
  cargoId?: number | null;
  q?: string;
}

function consulta(params: Record<string, string | number | null | undefined>): string {
  const u = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) if (v !== null && v !== undefined && v !== "") u.set(k, String(v));
  return u.toString();
}

export async function fetchSemana(lunes: string, f: FiltrosSemana = {}): Promise<SemanaDTO> {
  return api.get(`/programacion/semana?${consulta({ lunes, plantaId: f.plantaId, areaId: f.areaId, cargoId: f.cargoId, q: f.q?.trim() })}`);
}

export async function fetchPlantaSemana(plantaId: number, lunes: string): Promise<PlantaDiaDTO[]> {
  return api.get(`/programacion/planta/${plantaId}?${consulta({ lunes })}`);
}

export async function asignar(req: AsignarRequest): Promise<FilaSemana> {
  return api.post("/programacion/asignaciones", req);
}

export async function quitarAsignaciones(personalId: number, fechas: string[]): Promise<void> {
  await api.del(`/programacion/asignaciones?${consulta({ personalId, fechas: fechas.join(",") })}`);
}

export async function copiarSemanaAnterior(lunes: string): Promise<{ creadas: number }> {
  return api.post(`/programacion/semana/copiar-anterior?${consulta({ lunes })}`, {});
}

export async function enviarItinerarios(lunes: string): Promise<ResultadoEnvio> {
  return api.post(`/programacion/semana/enviar?${consulta({ lunes })}`, {});
}

export async function fetchTurnoSugerido(personalId: number, plantaId: number): Promise<number | null> {
  const r: { turnoId: number | null } = await api.get(`/programacion/turnos-sugerido?${consulta({ personalId, plantaId })}`);
  return r.turnoId;
}

export async function fetchServicios(desde: string, hasta: string, plantaId?: number | null): Promise<ServicioDTO[]> {
  return api.get(`/programacion/servicios?${consulta({ desde, hasta, plantaId })}`);
}

/** Días asignados de un trabajador en los próximos 14 días. */
export async function fetchProximasAsignaciones(personalId: number): Promise<CeldaSemana[]> {
  return api.get(`/programacion/trabajador/${personalId}`);
}
