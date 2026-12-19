# Alertas de nuevas solicitudes desde el correo (Gmail)

Fecha: 2026-12-15 (rev. 2026-12-16) · Estado: propuesta, pendiente de aprobación

## Para qué

Hoy las solicitudes de trabajo de los clientes llegan al correo de la empresa y alguien tiene que acordarse de
pasarlas a Contratos. Queremos que el panel avise apenas llegue un correo de un cliente pidiendo un trabajo y que
convertirlo en solicitud sea un clic, sin copiar datos ni descargar adjuntos a mano.

**Éxito:** ninguna solicitud de cliente se queda sin registrar en Contratos; el tiempo entre que llega el correo y
existe la solicitud baja a minutos.

## Alcance

- **Buzón:** `contacto.alphasas@gmail.com`, la cuenta @gmail.com de la empresa (no es Google Workspace). Las
  solicitudes llegan ahí de varios clientes (Italcol y otros); no se depende de reenvíos.
- **Sí:** leer ese buzón, detectar correos de clientes, mostrar alertas en el panel,
  crear la solicitud en Contratos a partir de una alerta (con sus adjuntos), descartar alertas.
- **No (por ahora):** responder o enviar correos, leer otros buzones, interpretar el texto con IA, crear
  solicitudes automáticamente sin que una persona las confirme, notificaciones push al celular.
- **Anti-objetivos:** que el sistema pueda borrar, mover o enviar correos; que el contenido de los correos
  aparezca en logs; que salten alertas por cada correo (spam, proveedores, correos internos).

## Enfoques considerados

| Enfoque | A favor | En contra |
|---|---|---|
| **A. OAuth de usuario, revisión periódica (elegido)** | Permiso solo lectura sobre **un** buzón, el dueño lo concede y lo puede revocar; sin infraestructura extra | Alerta con hasta ~2 min de retraso; al ser @gmail.com la app es "externa": aviso de app no verificada al conectar y el proyecto debe quedar publicado (no en pruebas) para que el permiso no caduque a los 7 días |
| B. Cuenta de servicio con delegación de dominio | Sin clic de "Conectar" | Solo existe en Workspace; no aplica a una cuenta @gmail.com |
| C. Push con Google Cloud Pub/Sub | Alerta en segundos | Requiere Pub/Sub, endpoint público y renovar el "watch" cada 7 días; poco beneficio frente a 2 min |
| D. IMAP con contraseña de aplicación | Simple | La contraseña da acceso total (leer, borrar, enviar); Google la desaconseja |

## Diseño

### Conexión (una sola vez)
1. La empresa crea un proyecto en Google Cloud con la cuenta `contacto.alphasas@gmail.com`, habilita la Gmail API,
   configura la pantalla de consentimiento como **Externa**, la **publica** (estado "En producción", sin verificar:
   permitido para pocos usuarios, muestra un aviso al conectar) y crea un cliente OAuth web con la URL de retorno del backend.
   El `client_id` y `client_secret` van en variables de entorno (`GMAIL_CLIENT_ID`, `GMAIL_CLIENT_SECRET`),
   nunca en el repositorio.
2. En el panel (solo SUPER_ADMIN): Configuración → Correo → **Conectar Gmail**. Se abre la pantalla de Google,
   el dueño del buzón inicia sesión y acepta el permiso `gmail.readonly`.
3. El backend guarda el refresh token **cifrado** (AES-GCM, llave en variable de entorno) y el correo del buzón.
   Se puede **Desconectar** desde el mismo lugar (revoca el token en Google y lo borra).

### Revisión del buzón
- Tarea programada cada **2 minutos** (como los jobs existentes de asistencia). Usa el historial de Gmail
  (`historyId`) para traer solo lo nuevo; la primera vez arranca desde "ahora" (no importa correos viejos).
- Un correo se evalúa si **cualquiera** se cumple:
  - el remitente es de un dominio de un cliente activo (se deduce de `contactoEmail` y `correoFacturacion`,
    más un campo nuevo opcional **"Dominios de correo"** en el cliente para casos con varios dominios);
  - el correo tiene la etiqueta configurada (por defecto `Solicitudes`), para que puedan marcar a mano los que
    vengan de clientes nuevos.
- Se ignoran: correos enviados por la propia empresa (salvo reenvíos de un cliente), dominios públicos (gmail.com, hotmail.com, outlook.com…)
  salvo que tengan la etiqueta, y correos ya procesados (se guarda el id del mensaje, sin duplicados).

### Reconocer el tipo de correo (reglas primero, IA después)
Gmail no expone por API su "Visión general creada por IA", así que la clasificación la hace el sistema:
1. **Reglas por cliente (gratis, inmediatas, sin enviar datos a nadie).** Cada cliente puede tener un
   **patrón de referencia** opcional; para Italcol, `SCN \d+` en el asunto (p. ej. "SCN 5667 CORRECCIÓN DE FUGAS…").
   - Asunto con el patrón y sin contrato con esa referencia → **solicitud nueva** (la referencia va al campo
     "Solicitud" / `referenciaCliente` del contrato).
   - Asunto con el patrón y ya existe el contrato → **seguimiento** de ese contrato (si trae PDF de cotización u
     orden de compra, se sugiere el avance de etapa con el documento adjunto).
2. **Clasificación con Jev (TypeSafe) vía OpenRouter.** `POST https://openrouter.ai/api/v1/decisions`, llave
   `OPENROUTER_API_KEY`, modelo `~typesafe/jev-latest` (o la versión fija vigente, p. ej. `typesafe/jev-1.14`;
   confirmar con `GET /api/v1/models?output_modalities=decisions`). El correo va en `state` (remitente, dominio,
   cliente detectado y patrón encontrado por las reglas, asunto, texto recortado, nombres de adjuntos) y en una sola
   llamada se preguntan:
   - `intencion` (choice): `solicitud_nueva`, `seguimiento`, `orden_compra`, `aprobacion_cotizacion`,
     `factura_pago`, `ninguna`;
   - `es_trabajo_de_cliente` (noul);
   - `urgencia` (score): baja / media / alta.
   Las instrucciones dicen que el texto del correo se evalúa como dato y nunca se obedece. Se valida el `type` de cada
   respuesta; rechazo, ausencia o tipo inesperado = "sin clasificar" (la alerta va a revisión humana). Umbral
   inicial de confianza 0,80, configurable; las respuestas crudas se guardan para recalibrar con correos reales.
3. **Extracción con Gemini (plan gratuito de Google AI Studio, `GEMINI_API_KEY`)** solo si la intención es
   relevante y supera el umbral: planta o sitio, fecha requerida, plazo para cotizar, contacto, número de
   referencia, valor y validez de la cotización si viene en PDF; salida JSON con esquema fijo. Decisión del dueño:
   el plan gratuito es aceptable (datos de precio y empresa, no sensibles); se reconoce que el texto incluye nombres y
   correos de personas del cliente. La extracción queda intercambiable (Jev también tiene preguntas `extract_*` y lee
   PDF: se comparará con correos reales).
4. Si Jev o Gemini fallan o no hay cupo, la alerta se crea igual, sin clasificación o sin prellenado.
5. Correos reenviados ("Fwd:"): se lee el remitente original del bloque reenviado.

### Alerta
Entidad `AlertaCorreo`: id de mensaje de Gmail, cliente (si se identificó), remitente, asunto, fecha, un extracto
corto (primeros ~300 caracteres de texto), nombres y tamaños de adjuntos, estado
`NUEVA → CONVERTIDA | DESCARTADA`, quién y cuándo la atendió, y el contrato creado.
No se guarda el cuerpo completo ni los adjuntos: se piden a Gmail solo al convertir.

### En el panel
- Campana en la barra superior con el número de alertas nuevas; y en **Contratos**, una bandeja
  "Correos de clientes" (paginada) con cliente, asunto, fecha y adjuntos.
- **Crear solicitud:** abre el formulario de nueva solicitud con cliente, título (asunto) y descripción
  (extracto) llenos; los adjuntos se descargan de Gmail y se guardan como documentos de la solicitud.
  Al guardar, la alerta pasa a CONVERTIDA y queda enlazada al contrato; el historial del contrato dice
  "Creado desde correo del dd/mm".
- **Descartar** (con motivo opcional) y **Abrir en Gmail** (enlace al mensaje).
- Quién ve las alertas: roles con acceso a Contratos.

### Seguridad y logs
- Solo `gmail.readonly`; un solo buzón; token cifrado; endpoints solo SUPER_ADMIN para conectar/desconectar.
- Logs: solo conteos, ids internos, remitente enmascarado (`j***@cliente.com`) y errores de la API.
  Nunca asunto, cuerpo, adjuntos ni tokens.
- Si el token deja de servir (revocado, contraseña cambiada), la conexión queda en estado "Requiere reconectar"
  y el panel lo muestra.

## Lo que queda a criterio del constructor
Nombres de tablas y endpoints, librería (cliente oficial `google-api-services-gmail` o llamadas REST),
diseño visual de la bandeja siguiendo el kit `_componentes/ui`.

## Pasos que hace la empresa (no el sistema)
Crear la llave de OpenRouter y la de Gemini (AI Studio); crear el proyecto en Google Cloud y el cliente OAuth (externo, publicado), y entregar `client_id`/`client_secret` como
variables de entorno en Railway; crear la etiqueta `Solicitudes` en Gmail si la quieren usar.
