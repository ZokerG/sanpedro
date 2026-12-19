# Integración del lector biométrico Hikvision DS-K1T804AMF con Orbytek

Guía técnica de todo lo configurado y probado el 18 de diciembre de 2026. Sirve para replicar la instalación donde el cliente y para implementar la integración en el backend.

> **Estado:** recepción de marcaciones en tiempo real **probada y funcionando** con el agente local (`agent.js`).
> El registro de trabajadores y huellas desde la web está **diseñado pero pendiente de probar** (sección 9).

---

## 1. Resumen de la arquitectura

```
┌──────────────────────── Oficina del cliente (red local) ────────────────────────┐
│                                                                                 │
│  [Lector DS-K1T804AMF] ◄── alertStream (HTTP + Digest, conexión abierta) ──┐    │
│     192.168.1.200                                                          │    │
│                                                                   [Agente local]│
│                                                                 Node.js, PC o   │
│                                                                 mini PC 24/7    │
└────────────────────────────────────────────────────────────────────────────┼────┘
                                                                             │ HTTPS (saliente)
                                                                             ▼
                                                              [Backend Orbytek en la nube]
                                                              POST /asistencia/marcaciones
```

**Por qué un agente local y no que el lector envíe directo a la nube:**

1. El envío automático del lector (HTTP Listening) **solo acepta dirección IP**, no dominio (`addressingFormatType opt="ipaddress"`). El backend necesitaría una IP pública fija.
2. En este firmware el envío automático **no aceptó JSON**, solo XML, y en la prueba no llegaron eventos al servidor.
3. Con el agente, la conexión la abre el agente hacia el lector (local) y hacia el backend (saliente HTTPS). **No hay que abrir puertos** en el router del cliente ni tener IP pública.
4. El agente también sirve para mandarle órdenes al lector (crear usuarios, capturar huellas), que el backend en la nube no puede alcanzar directamente.

---

## 2. Datos del equipo

| Campo | Valor |
|---|---|
| Modelo | DS-K1T804AMF (familia K1T804, igual al BMF cotizado) |
| Firmware | V1.4.21 build 260327 |
| Serial | GU8236269 |
| MAC | 88:DE:39:8A:09:71 |
| Tipo | ACS (control de acceso y asistencia) |
| Capacidad | 3.000 huellas, 3.000 tarjetas Mifare, 100.000 eventos |
| Alimentación | 12 V DC, mínimo 1 A (conector redondo, cables rojo/negro) |
| Red | RJ45 trasero (hundido, entra con el clip hacia la abertura) y Wi-Fi |
| Interfaz web | **No tiene.** `http://IP/` responde `404 Not Found`. Todo se configura por la API **ISAPI** o por iVMS-4200 |
| Autenticación API | HTTP **Digest** (`realm="DS-494C5555"`, `qop="auth"`) |

---

## 3. Puesta en marcha del equipo (paso a paso)

### 3.1 Conexión física
- Cable de red al router o switch de la oficina (preferible a Wi-Fi).
- Fuente de 12 V al conector redondo.
- El manojo de cables sueltos (cerradura, sensor de puerta, Wiegand, RS-485) **no se usa para asistencia**. Aislar las puntas con cinta.
- Los conectores blancos de la parte trasera son para ese manojo; no son necesarios para asistencia.

### 3.2 Activación (en la pantalla del lector)
- Al primer encendido pide **contraseña de activación** (8 a 16 caracteres).
- Rechaza contraseñas débiles ("Risky password"): debe mezclar **números y letras**. Ej. formato `########ab`.
- Escribir letras: **▲/▼** cambia el método de entrada (`[Number]`, `[Lowercase]`, `[Uppercase]`); cada tecla se presiona varias veces (2 = a/b/c).
- SADP (herramienta de Hikvision) **no es necesaria** y su versión de Mac no es compatible.

### 3.3 Administrador del equipo
- Después de activar pide **"Primero agregue un administrador"**.
- Se crea con ID (número de documento), nombre y huella (tipo **"Huella dactilar normal"**, 3 lecturas). Tarjeta: se deja vacía.
- **Entrar al menú:** mantener presionado **OK ~3 segundos** y autenticarse con la huella. Presionar OK una vez y poner la huella solo registra una marcación.

### 3.4 Red (en el lector: menú → Comunicación → Red)
- **IP de fábrica: `192.0.0.64`** (no la 192.168.1.64 de otros equipos Hikvision). Por eso no aparece en la red local.
- Configurar con DHCP **apagado**:

| Campo | Valor (red de prueba) |
|---|---|
| IP | 192.168.1.200 |
| Máscara | 255.255.255.0 |
| Puerta de enlace | 192.168.1.1 |

- En el cliente: usar una IP fija libre de su red, fuera del rango DHCP del router, y documentarla.

### 3.5 Hora y zona horaria (por ISAPI)
El equipo viene en UTC+8 (China). Corregir:

```bash
curl --digest -u admin -X PUT http://192.168.1.200/ISAPI/System/time \
  -H 'Content-Type: application/xml' \
  -d "<Time><timeMode>manual</timeMode><localTime>$(date +%Y-%m-%dT%H:%M:%S)</localTime><timeZone>CST+5:00:00</timeZone></Time>"
```

- En el formato de Hikvision **`CST+5:00:00` = UTC-5 (Bogotá)**. El signo va invertido.
- Respuesta esperada: `<statusString>OK</statusString>`.
- Después de esto, los eventos llegan con `-05:00`. Los eventos anteriores al cambio quedan con `+08:00`.
- **Pendiente para producción:** configurar NTP (`timeMode=NTP`) para que no se desfase.

---

## 4. Comandos ISAPI usados (referencia)

Todos con `curl --digest -u admin` (curl pide la contraseña sin dejarla en el historial).

| Acción | Método y ruta | Resultado en la prueba |
|---|---|---|
| Info del equipo | `GET /ISAPI/System/deviceInfo` | OK |
| Ajustar hora | `PUT /ISAPI/System/time` | OK |
| Buscar eventos guardados | `POST /ISAPI/AccessControl/AcsEvent?format=json` | OK (JSON) |
| Escuchar eventos en vivo | `GET /ISAPI/Event/notification/alertStream` | OK (multipart JSON) |
| Capacidades de envío HTTP | `GET /ISAPI/Event/notification/httpHosts/capabilities` | OK |
| Configurar envío HTTP | `PUT /ISAPI/Event/notification/httpHosts` | Guardado en host 2 con XML; **no llegaron eventos** |
| Reiniciar | `PUT /ISAPI/System/reboot` | OK |

### 4.1 Buscar eventos guardados en el lector

```bash
curl --digest -u admin -X POST 'http://192.168.1.200/ISAPI/AccessControl/AcsEvent?format=json' \
  -H 'Content-Type: application/json' \
  -d '{"AcsEventCond":{"searchID":"1","searchResultPosition":0,"maxResults":10,"major":5,"minor":0}}'
```

- `major: 5` = eventos de acceso; `minor: 0` = todos los subtipos.
- Paginar con `searchResultPosition` y `maxResults`. La respuesta trae `numOfMatches` y `totalMatches`.
- Admite filtros de fecha `startTime` / `endTime` (formato `2026-12-18T00:00:00-05:00`) y `minor: 38` para traer solo huellas. **Se usará para recuperar marcaciones perdidas** (sección 8).

### 4.2 Escuchar eventos en vivo (alertStream)

```bash
curl --digest -u admin -N http://192.168.1.200/ISAPI/Event/notification/alertStream
```

- Conexión que **queda abierta** y entrega cada evento como una parte multipart separada por `--boundary`, con `Content-Type: application/json`.
- **Cupos limitados:** el lector admite pocas conexiones de escucha a la vez. Si quedan conexiones colgadas, responde `200 OK` con solo 40 bytes (`<?xml version="1.0" encoding="UTF-8"?>`) y corta. **Solución:** cerrar las demás conexiones y esperar 2–3 minutos, o reiniciar el lector. El agente espera 60 s si detecta este caso.

### 4.3 Envío automático (HTTP Listening): hallazgos

Se deja documentado aunque **no se usará**:

- Capacidades: 2 hosts, protocolos `HTTP` y `EHome`, formatos `XML`, `querystring` y `JSON`, **solo IP**, puertos 1024–65535.
- **El host 1 está reservado para EHome:** lo que se guarde ahí queda como `protocolType=EHome` con URL vacía.
- **El host 2 es el HTTP:** aceptó la configuración solo con `parameterFormatType=XML` (con `JSON` responde `badParameters`).
- El XML debe ir en **una sola línea, sin `<?xml ...?>`** (si no, `badXmlFormat`), con `version="2.0"` y `xmlns` en la raíz, e incluir `SubscribeEvent`.
- `POST /ISAPI/Event/notification/httpHosts/1/test` respondió `invalidID`.
- Aun configurado, los eventos **no llegaron** al servidor de prueba. Pudo ser el firewall de macOS; no se siguió depurando.

Configuración que sí guardó (host 2):

```xml
<HttpHostNotificationList version="2.0" xmlns="http://www.isapi.org/ver20/XMLSchema"><HttpHostNotification><id>2</id><url>/hik/events</url><protocolType>HTTP</protocolType><parameterFormatType>XML</parameterFormatType><addressingFormatType>ipaddress</addressingFormatType><ipAddress>192.168.1.18</ipAddress><portNo>3000</portNo><httpAuthenticationMethod>none</httpAuthenticationMethod><SubscribeEvent><eventMode>all</eventMode></SubscribeEvent></HttpHostNotification></HttpHostNotificationList>
```

**Pendiente:** limpiar los hosts 1 y 2 (dejarlos sin IP) antes de instalar donde el cliente.

---

## 5. Formato de los eventos

### 5.1 Evento en vivo (alertStream), marcación con huella

```json
{
  "ipAddress": "192.168.1.200",
  "portNo": 80,
  "protocol": "HTTP",
  "dateTime": "2026-12-18T12:37:26-05:00",
  "activePostCount": 1,
  "eventType": "AccessControllerEvent",
  "eventState": "active",
  "eventDescription": "Access Controller Event",
  "AccessControllerEvent": {
    "deviceName": "DS-K1T804AMF",
    "majorEventType": 5,
    "subEventType": 38,
    "cardType": 1,
    "cardReaderNo": 1,
    "doorNo": 1,
    "employeeNoString": "1234567890",
    "serialNo": 31,
    "userType": "normal",
    "attendanceStatus": "undefined",
    "statusValue": 0,
    "picturesNumber": 0,
    "purePwdVerifyEnable": true
  }
}
```

Campos que importan:

| Campo | Uso |
|---|---|
| `AccessControllerEvent.employeeNoString` | **Número de documento del trabajador** (el ID con el que se registró en el lector) |
| `dateTime` | Fecha y hora **con zona** (`-05:00`). Guardar tal cual o en UTC |
| `AccessControllerEvent.subEventType` | Tipo de evento (tabla 5.3) |
| `AccessControllerEvent.serialNo` | Consecutivo del evento en el lector. **Sirve para evitar duplicados y para recuperar lo perdido** |
| `ipAddress` / `deviceName` | Identificar el equipo |

> En el **alertStream** el tipo viene como `majorEventType` / `subEventType` y la hora como `dateTime`.
> En la **búsqueda AcsEvent** vienen como `major` / `minor` y la hora como `time`. El backend debe normalizar ambos.

### 5.2 Evento de búsqueda (AcsEvent), mismo tipo de marcación

```json
{
  "major": 5,
  "minor": 38,
  "time": "2026-12-19T01:10:47+08:00",
  "cardType": 1,
  "cardReaderNo": 1,
  "doorNo": 1,
  "employeeNoString": "1234567890",
  "serialNo": 11,
  "userType": "normal",
  "attendanceStatus": "undefined",
  "statusValue": 0
}
```

### 5.3 Códigos vistos en las pruebas

| major | minor / subEventType | Significado | ¿Es marcación? |
|---|---|---|---|
| 5 | **38** | Huella reconocida | **Sí** |
| 5 | **1** | Tarjeta válida | **Sí** (si se usan tarjetas) |
| 5 | 9 | Tarjeta no registrada (trae `cardNo`, sin empleado) | No (se puede registrar como alerta) |
| 5 | 21 | Puerta abierta (simulada tras cada acceso) | No |
| 5 | 22 | Puerta cerrada | No |
| 5 | 155 | Apareció con `employeeNoString` al entrar al menú de administrador | No (verificar) |
| 2 | 1024 | Evento del sistema al arrancar | No |

**Regla del backend:** guardar como marcación solo `major=5` y `minor ∈ {38, 1}` **con** `employeeNoString` no vacío.

`attendanceStatus` llega como `"undefined"`: el lector no clasifica entrada/salida. **El backend debe determinar entrada o salida** (por orden de marcaciones del día, por turno o por ventana de tiempo).

---

## 6. Agente local (`agent.js`)

Código completo en el **Anexo A**. Resumen:

- Node.js 18+, **sin dependencias** (`http` y `crypto` nativos).
- Implementa **Digest** a mano: primera petición → `401` con `nonce` → segunda petición firmada → `200` y stream abierto.
- Mantiene la conexión con `keep-alive` (Node puede mandar `Connection: close` por defecto).
- Parsea el multipart separando por `--boundary` y tomando el JSON de cada parte.
- Filtra marcaciones (`38` huella, `1` tarjeta, con cédula) y deduplica por `serialNo` en la sesión.
- Reenvía al backend por `POST` con `Bearer` token y **5 reintentos** con espera creciente.
- Reconecta solo cada 5 s si se cae; **espera 60 s si el lector corta de inmediato** (cupos ocupados).

Variables de entorno:

| Variable | Obligatoria | Ejemplo |
|---|---|---|
| `HIK_PASS` | Sí | contraseña del lector |
| `HIK_HOST` | No (por defecto 192.168.1.200) | `192.168.1.200` |
| `HIK_USER` | No (por defecto admin) | `admin` |
| `BACKEND_URL` | No (si falta, solo imprime) | `https://api.orbytek.com.co/asistencia/marcaciones` |
| `BACKEND_TOKEN` | Recomendado | token del dispositivo |
| `DEBUG` | No | `1` para ver el stream crudo |

Ejecución sin dejar la contraseña en el historial:

```bash
read -s HIK_PASS && export HIK_PASS && node agent.js
```

Lo que envía al backend:

```json
{
  "dispositivo": "DS-K1T804AMF",
  "ipDispositivo": "192.168.1.200",
  "serialEvento": 31,
  "cedula": "1234567890",
  "fechaHora": "2026-12-18T12:37:26-05:00",
  "metodo": "huella"
}
```

**Pendiente para producción:**
- Correrlo como servicio (`pm2` con `pm2 startup` y `pm2 save`, o servicio de Windows con NSSM) en un equipo de la oficina encendido 24/7.
- Guardar el último `serialNo` enviado en disco y recuperar lo perdido al reconectar (sección 8).
- Cola local en disco si el backend no responde tras los reintentos (hoy solo se registra en consola).
- Enviar un latido periódico al backend para el panel de estado del equipo.

---

## 7. Lo que debe implementar el backend

### 7.1 Endpoint de marcaciones

`POST /asistencia/marcaciones`

- **Autenticación por dispositivo:** `Authorization: Bearer <token>`; cada lector o agente tiene su token, registrado en el panel.
- **Cuerpo:** el JSON de la sección 6.
- **Idempotencia:** restricción única en `(dispositivo_id, serial_evento)`. Si llega repetido, responder `200` sin duplicar (el agente reintenta y la recuperación reenvía).
- **Validaciones:** cédula existente y activa (si no existe, guardar como "no reconocida" para revisión, no descartar), y `fechaHora` válida con zona.
- **Respuesta:** `200 {"ok": true}` o `201`. Cualquier error 5xx hace que el agente reintente.

### 7.2 Modelo de datos sugerido

```sql
-- Equipos biométricos
CREATE TABLE dispositivos_biometricos (
  id              UUID PRIMARY KEY,
  nombre          TEXT NOT NULL,          -- "Lector oficina"
  modelo          TEXT,                   -- DS-K1T804AMF
  serial          TEXT UNIQUE,            -- GU8236269
  ip_local        TEXT,                   -- 192.168.1.200
  token_hash      TEXT NOT NULL,          -- hash del token del agente
  ultimo_contacto TIMESTAMPTZ,            -- para el panel de estado
  ultimo_serial   INTEGER DEFAULT 0,      -- último serialNo recibido
  activo          BOOLEAN DEFAULT TRUE
);

-- Marcaciones crudas recibidas del lector
CREATE TABLE marcaciones_biometricas (
  id              UUID PRIMARY KEY,
  dispositivo_id  UUID REFERENCES dispositivos_biometricos(id),
  serial_evento   INTEGER NOT NULL,
  cedula          TEXT NOT NULL,
  trabajador_id   UUID NULL,              -- se llena si la cédula existe
  fecha_hora      TIMESTAMPTZ NOT NULL,
  metodo          TEXT NOT NULL,          -- huella | tarjeta
  recibido_en     TIMESTAMPTZ DEFAULT now(),
  procesada       BOOLEAN DEFAULT FALSE,  -- ya convertida en asistencia
  UNIQUE (dispositivo_id, serial_evento)
);
```

### 7.3 Conversión a asistencia
- Cada marcación cruda se asocia al trabajador por cédula y a su turno del día.
- Entrada o salida: la primera marcación dentro de la ventana del turno es entrada; la siguiente, después de un mínimo configurable (por ejemplo 5 min), es salida. Marcaciones repetidas dentro de esa ventana se ignoran.
- Debe tratarse igual que una marcación desde la app (mismo cálculo de retrasos y cierre automático de turnos), con `origen = 'biometrico'`.
- Si llegan marcaciones tarde (recuperación), se recalcula la asistencia de ese día.

### 7.4 Panel de estado del equipo
- Última conexión (`ultimo_contacto`) y alerta si pasan más de X minutos sin latido.
- Marcaciones recibidas hoy y las rechazadas (cédula no registrada).

---

## 8. Recuperación de marcaciones perdidas (pendiente de implementar)

Si el agente, la red o el backend se caen, el lector **sigue guardando** las marcaciones (hasta 100.000). Al reconectar:

1. El agente lee su último `serialNo` enviado (guardado en disco o pedido al backend).
2. Consulta `POST /ISAPI/AccessControl/AcsEvent?format=json` con `major: 5`, `minor: 38` (y `1` si hay tarjetas), con `startTime` desde la última marcación conocida, paginando.
3. Envía al backend las que tengan `serialNo` mayor al último. El backend descarta duplicados por la restricción única.
4. Recién después abre el `alertStream`.

---

## 9. Registro de trabajadores y huellas desde la web (pendiente de probar)

**Objetivo:** el administrador crea al trabajador en Orbytek y el trabajador solo pone el dedo en el lector, sin usar el menú del equipo.

### 9.1 Flujo

1. En la web: se crea el trabajador, se registra su **autorización de tratamiento de datos biométricos (Ley 1581 de 2012)** y se da clic en "Registrar huella".
2. El backend crea una **orden pendiente** para el dispositivo.
3. El agente consulta cada pocos segundos `GET /dispositivos/{id}/ordenes-pendientes` (el backend no puede llegar al lector).
4. El agente ejecuta en el lector:
   - Crear o actualizar el usuario (`UserInfo/Record` o `UserInfo/Modify`).
   - Poner el lector en modo captura (`CaptureFingerPrint`): la pantalla pide el dedo.
   - Asignar la plantilla capturada al usuario (`FingerPrint/SetUp`).
5. El agente reporta el resultado (`POST /dispositivos/{id}/ordenes/{ordenId}/resultado`) y la web muestra "Huella registrada".
6. Igual para **desactivar o borrar** trabajadores que salen (`UserInfo/Delete`).

### 9.2 Comandos a probar

Crear usuario:

```bash
curl --digest -u admin -X POST 'http://192.168.1.200/ISAPI/AccessControl/UserInfo/Record?format=json' \
  -H 'Content-Type: application/json' \
  -d '{"UserInfo":{"employeeNo":"123456","name":"Prueba","userType":"normal","Valid":{"enable":true,"beginTime":"2026-01-01T00:00:00","endTime":"2036-12-31T23:59:59"},"doorRight":"1","RightPlan":[{"doorNo":1,"planTemplateNo":"1"}]}}'
```

Capturar huella (al ejecutarlo, poner el dedo en el lector):

```bash
curl --digest -u admin -X POST http://192.168.1.200/ISAPI/AccessControl/CaptureFingerPrint \
  -H 'Content-Type: application/xml' \
  -d '<CaptureFingerPrintCond version="2.0" xmlns="http://www.isapi.org/ver20/XMLSchema"><fingerNo>1</fingerNo></CaptureFingerPrintCond>'
```

Se espera una respuesta con `<fingerData>` en base64. El paso siguiente (`FingerPrint/SetUp` con `employeeNo`, `fingerPrintID` y `fingerData`) se arma con esa respuesta.

Otros que se van a necesitar (por confirmar en este firmware):
- `GET /ISAPI/AccessControl/UserInfo/capabilities?format=json`: campos admitidos.
- `POST /ISAPI/AccessControl/UserInfo/Search?format=json`: listar usuarios del lector (para sincronizar).
- `PUT /ISAPI/AccessControl/UserInfo/Delete?format=json`: borrar usuarios.
- `GET /ISAPI/AccessControl/CaptureFingerPrint/capabilities`: verificar que la captura remota está soportada.

**Nota:** la plantilla de huella (`fingerData`) es un dato biométrico. Si se guarda en el backend (por ejemplo para cargarla en un segundo lector), debe ir cifrada y cubierta por la autorización del trabajador. Si no hace falta, **no guardarla**: que quede solo en el lector.

---

## 10. Seguridad y cumplimiento

- **Contraseña del lector:** cambiarla después de las pruebas por una fuerte, guardarla en un gestor y **nunca pegarla en chats ni en comandos con historial**. Usar `read -s` o `curl -u admin` sin la clave para que la pida.
- **ISAPI usa Digest sobre HTTP** sin cifrado: el lector debe quedar solo en la red local, nunca expuesto a internet.
- **Agente → backend:** siempre HTTPS con token por dispositivo, revocable desde el panel.
- **Ley 1581 de 2012:** las huellas son datos sensibles. Se necesita autorización previa, expresa e informada de cada trabajador, una política de tratamiento y la opción de revocar y borrar. El software provee el formato; el cliente recoge las firmas.
- Al dar de baja a un trabajador: borrarlo del lector (huella incluida), no solo desactivarlo en la web.

---

## 11. Checklist de instalación donde el cliente

- [ ] Punto de red cableado cerca del lector, conector RJ45 bien ponchado.
- [ ] Fuente de 12 V, idealmente conectada a una UPS junto con el router y el equipo del agente.
- [ ] Activar el lector con contraseña fuerte y crear el administrador.
- [ ] IP fija libre de la red del cliente, fuera del rango DHCP. Documentarla.
- [ ] Hora y zona `CST+5:00:00`, y NTP.
- [ ] Limpiar los hosts HTTP 1 y 2.
- [ ] Equipo del agente 24/7, con Node 18+, `agent.js` como servicio y variables de entorno configuradas.
- [ ] Registrar el dispositivo en el panel de Orbytek y generar su token.
- [ ] Recoger las autorizaciones de datos biométricos antes de enrolar.
- [ ] Enrolar a los trabajadores con ID = número de documento, igual al de Orbytek.
- [ ] Prueba final: marcar con 2 o 3 personas y verificar que aparecen en el panel con la hora correcta.
- [ ] Prueba de corte: desconectar internet, marcar, reconectar y verificar que se recuperan las marcaciones.

---

## 12. Problemas encontrados y soluciones

| Problema | Causa | Solución |
|---|---|---|
| El cable de red "no entraba" | El RJ45 está hundido y el capuchón del cable choca | Meterlo recto, con el clip hacia la abertura |
| SADP no instala en Mac | Versión no compatible | No hace falta: activar y poner la IP desde la pantalla |
| "Risky password" | Contraseña solo numérica o en secuencia | Mezclar números y letras |
| OK + huella solo dice "autorizado" | Eso es una marcación | Mantener OK 3 s para entrar al menú |
| No aparecía en la red | IP de fábrica 192.0.0.64 | Cambiar a 192.168.1.x desde el menú |
| `404 Not Found` en el navegador | El modelo no tiene interfaz web | Usar ISAPI con curl |
| Hora con `+08:00` | Zona de fábrica China | `PUT /ISAPI/System/time` con `CST+5:00:00` |
| `badParameters` en httpHosts | JSON no admitido; host 1 reservado para EHome | Host 2 con XML (al final no se usa) |
| `badXmlFormat` en httpHosts | Encabezado `<?xml?>` o saltos de línea | XML en una sola línea sin encabezado |
| alertStream responde 40 bytes y corta | Cupos de escucha ocupados por conexiones colgadas | Cerrar las demás, esperar 2–3 min o reiniciar |
| Agente con `urllib` cortaba la conexión | La librería no mantenía el stream con Digest | Digest propio con `http` nativo y keep-alive |

---

## Anexo A: `agent.js` (versión probada)

```js
// agent.js — Agente local para el lector Hikvision (DS-K1T804AMF)
// Se conecta al lector (alertStream), recibe las marcaciones en tiempo real
// y las reenvía a tu backend. Corre en un PC/mini PC de la oficina del cliente.
//
// No necesita instalar nada (Node 18+).
// Correr:    read -s HIK_PASS && export HIK_PASS && node agent.js
// Con backend: BACKEND_URL='https://api.tudominio.com/asistencia/marcaciones' node agent.js

const http = require('http');
const crypto = require('crypto');

const HIK_HOST = process.env.HIK_HOST || '192.168.1.200';
const HIK_USER = process.env.HIK_USER || 'admin';
const HIK_PASS = process.env.HIK_PASS;
const BACKEND_URL = process.env.BACKEND_URL;          // si no está, solo imprime en consola
const BACKEND_TOKEN = process.env.BACKEND_TOKEN || ''; // token del dispositivo para tu backend

// subEventType que cuentan como marcación de asistencia
const MARCACIONES = {
  38: 'huella',
  1: 'tarjeta',
};

if (!HIK_PASS) {
  console.error('Falta HIK_PASS (contraseña del lector).');
  process.exit(1);
}

const vistos = new Set(); // evita duplicados (serialNo) dentro de la sesión

async function enviarAlBackend(marcacion) {
  if (!BACKEND_URL) return;
  for (let intento = 1; intento <= 5; intento++) {
    try {
      const r = await fetch(BACKEND_URL, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          ...(BACKEND_TOKEN && { Authorization: `Bearer ${BACKEND_TOKEN}` }),
        },
        body: JSON.stringify(marcacion),
      });
      if (r.ok) return;
      console.warn(`Backend respondió ${r.status}, intento ${intento}`);
    } catch (e) {
      console.warn(`Error enviando al backend (intento ${intento}):`, e.message);
    }
    await new Promise(res => setTimeout(res, 2000 * intento));
  }
  console.error('No se pudo enviar la marcación, revisar:', marcacion);
}

function procesarEvento(ev) {
  if (ev.eventType !== 'AccessControllerEvent') return; // heartbeats u otros
  const ace = ev.AccessControllerEvent || {};
  const metodo = MARCACIONES[ace.subEventType];
  if (!metodo || !ace.employeeNoString) return; // puerta abierta/cerrada, no registrados, etc.

  const clave = `${ace.serialNo}`;
  if (vistos.has(clave)) return;
  vistos.add(clave);

  const marcacion = {
    dispositivo: ace.deviceName,
    ipDispositivo: ev.ipAddress,
    serialEvento: ace.serialNo,
    cedula: ace.employeeNoString,
    fechaHora: ev.dateTime, // ISO con zona, ej. 2026-12-18T12:28:59-05:00
    metodo,
  };
  console.log('Marcación:', marcacion);
  enviarAlBackend(marcacion);
}

// Separa el stream multipart (--boundary) en eventos JSON
function crearParser(onEvento) {
  let buffer = '';
  return chunk => {
    buffer += chunk.toString('utf8');
    const partes = buffer.split('--boundary');
    buffer = partes.pop(); // la última puede venir incompleta
    for (const parte of partes) {
      const inicio = parte.indexOf('{');
      const fin = parte.lastIndexOf('}');
      if (inicio === -1 || fin === -1) continue;
      try {
        onEvento(JSON.parse(parte.slice(inicio, fin + 1)));
      } catch {
        // parte no JSON (XML o incompleta): se ignora
      }
    }
  };
}

// --- Autenticación Digest hecha a mano (sin librerías) ---
const md5 = s => crypto.createHash('md5').update(s).digest('hex');

const agente = new http.Agent({ keepAlive: true });

function pedir(path, headers = {}) {
  return new Promise((resolve, reject) => {
    const req = http.request(
      {
        host: HIK_HOST,
        port: 80,
        path,
        method: 'GET',
        agent: agente,
        headers: { Accept: '*/*', Connection: 'keep-alive', ...headers },
      },
      resolve
    );
    req.on('error', reject);
    req.end();
  });
}

function cabeceraDigest(wwwAuth, path) {
  const p = {};
  wwwAuth.replace(/(\w+)="?([^",]+)"?/g, (_, k, v) => (p[k] = v));
  const nc = '00000001';
  const cnonce = crypto.randomBytes(8).toString('hex');
  const ha1 = md5(`${HIK_USER}:${p.realm}:${HIK_PASS}`);
  const ha2 = md5(`GET:${path}`);
  const response = md5(`${ha1}:${p.nonce}:${nc}:${cnonce}:auth:${ha2}`);
  return (
    `Digest username="${HIK_USER}", realm="${p.realm}", nonce="${p.nonce}", uri="${path}", ` +
    `qop=auth, nc=${nc}, cnonce="${cnonce}", response="${response}"` +
    (p.opaque ? `, opaque="${p.opaque}"` : '')
  );
}

async function escuchar() {
  const path = '/ISAPI/Event/notification/alertStream';
  while (true) {
    try {
      console.log(`Conectando a http://${HIK_HOST}${path} ...`);

      // 1) Primera petición: el lector responde 401 con el "nonce"
      const r1 = await pedir(path);
      r1.resume();
      if (r1.statusCode !== 401) throw new Error(`Esperaba 401, llegó ${r1.statusCode}`);

      // 2) Segunda petición con la firma Digest: queda abierta recibiendo eventos
      const res = await pedir(path, {
        Authorization: cabeceraDigest(r1.headers['www-authenticate'], path),
      });
      if (res.statusCode !== 200) throw new Error(`HTTP ${res.statusCode} (¿contraseña?)`);
      console.log('Conectado. Esperando marcaciones...');

      const parser = crearParser(procesarEvento);
      const inicio = Date.now();
      let bytes = 0;
      await new Promise((resolve, reject) => {
        res.on('data', chunk => {
          bytes += chunk.length;
          if (process.env.DEBUG) console.log('[debug] recibido:\n' + chunk.toString('utf8'));
          parser(chunk);
        });
        res.on('close', () =>
          console.warn(`[debug] conexión abierta ${((Date.now() - inicio) / 1000).toFixed(1)} s, ${bytes} bytes recibidos`)
        );
        res.on('end', resolve);
        res.on('error', reject);
      });
      console.warn('El lector cerró la conexión.');
      // Si cortó casi de inmediato, el lector suele tener los cupos de escucha ocupados:
      // esperar más para que los libere en vez de saturarlo con reintentos.
      if (Date.now() - inicio < 3000) {
        console.warn('Cierre inmediato: esperando 60 s antes de reintentar.');
        await new Promise(r => setTimeout(r, 60000));
        continue;
      }
    } catch (e) {
      console.warn('Conexión perdida:', e.message);
    }
    await new Promise(r => setTimeout(r, 5000)); // reintenta en 5 s
  }
}

escuchar();
```
