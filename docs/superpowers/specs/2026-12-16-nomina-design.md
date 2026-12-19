# Nómina desde la asistencia — diseño

Aprobado por el usuario el 2026-12-16. El desprendible PDF se revisa con el usuario al final ("lo hacemos bien profesional").

## Intención
Pagar a cada operario lo que trabajó (días, horas extra y recargos) a partir de la asistencia, entregarle un
documento con el detalle y llevar el pago al Balance como gasto. Paso hacia "conectar todo".

## Decisiones del usuario
- Forma de pago por trabajador (opción C): salario mensual, por día o por hora.
- Periodo quincenal (1–15, 16–fin de mes) y periodo libre cuando haga falta.
- Documentos del trabajador a la mano en su ficha.
- Desprendible PDF profesional con logo; se revisa junto con el usuario.

## Reglas de cálculo (valores editables en Configuración de nómina; valores por defecto de dic. 2026)
- Jornada ordinaria semanal 42 h (Ley 2101, desde 15-jul-2026). Horas del mes = jornada × 5 (48→240, 42→210).
- Noche de 19:00 a 06:00 (Ley 2466). Recargo nocturno 35 %, extra diurna 25 %, extra nocturna 75 %,
  dominical/festivo 90 % (Ley 2466, desde 1-jul-2026). Festivos de Colombia calculados (Ley Emiliani y Pascua).
- SMMLV 2026 $1.750.905 y auxilio de transporte $249.095 (el usuario debe confirmarlos). Salud 4 %, pensión 4 %.
- Cada minuto trabajado (sin el descanso) se clasifica en diurno/nocturno y ordinario/dominical; los últimos
  `minutosExtra` de la jornada son extra.
- Valor hora: salario / horas del mes; día: tarifa × 6 / jornada; hora: la tarifa.
- Básico: salario: salario/30 × días del periodo (quincena = 15, libre = días calendario, máx. 30);
  día: tarifa × días trabajados; hora: tarifa × horas ordinarias.
- Recargos sobre horas ordinarias: nocturno, dominical, dominical + nocturno.
- Extras: valor hora × (1 + %) según tipo (dominical suma su recargo). Si el trabajador por día/hora tiene
  "valor hora extra" propio, todas sus extras se pagan a ese valor.
- Auxilio de transporte solo con salario ≤ 2 SMMLV: auxilio/30 × días del periodo.
- Salud y pensión solo con salario, sobre básico + recargos + extras.
- Novedades en borrador: bonificaciones (no salariales) y descuentos, con concepto.
- Neto = devengado − deducciones. Pesos enteros, HALF_UP.
- Ausencias: días laborales del turno (sin festivos) sin asistencia; informativas, no descuentan solas.

## Flujo
Borrador (recalcular, novedades, eliminar) → Aprobada (solo super admin) → Pagada (fecha de pago). Al pagarla,
el neto total entra al Balance como gasto "Nómina". Desprendible PDF por persona: descarga y envío por correo
(SMTP de la empresa) al correo del trabajador.

## Datos y permisos
- Módulo nuevo NOMINA (barra lateral, perfiles). Salarios y tarifas viven en Nómina → Salarios, no en la ficha
  (solo los ve quien tiene el módulo).
- Documentos del trabajador: sección en la ficha (ver, subir, verificar, rechazar). Tipos nuevos: EPS, ARL,
  pensión, caja de compensación, examen médico, certificado de alturas, hoja de vida (no obligatorios).

## Fuera de alcance
Prestaciones (prima, cesantías, vacaciones), aportes del empleador, nómina electrónica DIAN.
