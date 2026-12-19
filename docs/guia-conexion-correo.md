# Guía: conectar el correo de la empresa a Orbytek Operativo

Con esto, los correos de los clientes que lleguen a `contacto.alphasas@gmail.com` aparecen en
**Contratos → Correos**, con un contador en el menú lateral. Desde ahí se crea la solicitud en un clic.

El sistema **solo lee** el correo (permiso `gmail.readonly`): no envía, no borra y no mueve nada.
Cada paso con contraseñas o llaves lo hace la persona dueña de la cuenta; las llaves van **solo** en las variables
de entorno del servidor, nunca en el código ni en el repositorio.

---

## 1. Proyecto en Google Cloud (una sola vez)

Hazlo con la cuenta `contacto.alphasas@gmail.com`.

1. Entra a <https://console.cloud.google.com/> y crea un proyecto (por ejemplo, "Orbytek correo").
2. **APIs y servicios → Biblioteca** → busca **Gmail API** → **Habilitar**.
3. **APIs y servicios → Pantalla de consentimiento de OAuth** (en la consola nueva: *Google Auth Platform*):
   - Tipo de usuario: **Externo**.
   - Nombre de la app: "Orbytek Operativo". Correo de asistencia: el de la empresa.
   - Permisos (*scopes*): agrega `https://www.googleapis.com/auth/gmail.readonly`.
   - **Publica la app** (estado *En producción*). Si se queda *En pruebas*, Google corta el permiso a los 7 días
     y habría que reconectar cada semana. No hace falta pasar la verificación de Google: solo verás un aviso
     de "app no verificada" al conectar (paso 5).
4. **APIs y servicios → Credenciales → Crear credenciales → ID de cliente de OAuth**:
   - Tipo: **Aplicación web**.
   - **URI de redireccionamiento autorizados** (agrega las dos):
     - `https://<dominio-del-backend>/api/correo/oauth/callback` (producción, Railway)
     - `http://localhost:8080/api/correo/oauth/callback` (pruebas locales)
   - Guarda el **ID de cliente** y el **Secreto del cliente**.

## 2. Llave de IA (opcional)

Sin esta llave todo funciona igual, solo que sin clasificación ni prellenado automático.
Una sola llave de **OpenRouter** (<https://openrouter.ai/keys> → *Create key*) sirve para las dos cosas:

- **Jev** clasifica la intención del correo (solicitud nueva, seguimiento, orden de compra…).
- Un modelo económico (por defecto `deepseek/deepseek-v4.1-flash`) saca los datos para prellenar la solicitud.
  El texto de los PDF lo extrae el propio servidor; las imágenes del correo (capturas, fotos; hasta 4) sí van al modelo,
  que resume en la descripción todo lo relevante. El modelo elegido debe aceptar imágenes.

Ambos cobran por uso (fracciones de centavo de dólar por correo); revisa el saldo en OpenRouter.

## 3. Variables de entorno del backend (Railway)

| Variable | Valor |
|---|---|
| `APP_WEB_URL` | URL del panel, p. ej. `https://panel.tudominio.com` (sin `/` al final) |
| `GMAIL_CLIENT_ID` | ID de cliente del paso 1.4 |
| `GMAIL_CLIENT_SECRET` | Secreto del cliente del paso 1.4 |
| `GMAIL_REDIRECT_URI` | `https://<dominio-del-backend>/api/correo/oauth/callback`, **idéntica** a la registrada |
| `CORREO_CIFRADO_LLAVE` | Generar con `openssl rand -base64 32` (cifra el permiso guardado; no la cambies después o habrá que reconectar) |
| `CORREO_ETIQUETA` | Opcional. Etiqueta de Gmail que también genera alertas (por defecto `Solicitudes`) |
| `OPENROUTER_API_KEY` | Opcional. Llave de OpenRouter |
| `JEV_MODELO` | Opcional. Por defecto `~typesafe/jev-latest` |
| `JEV_UMBRAL` | Opcional. Confianza mínima para no marcar "Revisar" (por defecto `0.80`) |
| `EXTRACCION_MODELO` | Opcional. Modelo de OpenRouter para el prellenado (por defecto `deepseek/deepseek-v4.1-flash`) |

Reinicia el backend después de cambiarlas.

## 4. Clientes

En **Contratos → Clientes**, edita cada cliente y llena:

- **Dominios de correo**: p. ej. `italcol.com` (varios separados por coma). Así se reconoce quién escribe,
  incluso en correos **reenviados** desde la cuenta de la empresa.
- **Patrón de la referencia en el asunto** (opcional): expresión para el número de solicitud, p. ej. `SCN\s*\d+`.
  Si llega un correo con un número que ya tiene un contrato, se marca como **Seguimiento** de ese contrato.

Correos de clientes que escriben desde Gmail, Hotmail, etc. no se reconocen por dominio: para esos, ponles en
Gmail la etiqueta `Solicitudes` (a mano o con un filtro de Gmail que crees tú) y también generan alerta.

## 5. Conectar

1. En el panel, con un usuario **super administrador**: **Contratos → Correos → Conectar Gmail**.
2. Elige `contacto.alphasas@gmail.com`. Si aparece "Google no verificó esta app": **Configuración avanzada →
   Ir a Orbytek Operativo (no seguro)**. Es tu propia app del paso 1.
3. Acepta el permiso de **ver tus mensajes**. Vuelves al panel con el aviso "Correo conectado".

Desde ese momento se revisa cada 2 minutos. **Los correos anteriores a la conexión no se importan.**

## Si algo falla

- **"Hay que volver a conectar el correo"**: Google revocó el permiso (cambio de contraseña, permiso quitado en
  <https://myaccount.google.com/permissions>, o la app seguía *En pruebas*). Pulsa **Volver a conectar**.
- **"Falta configurar las credenciales de Google en el servidor"**: faltan `GMAIL_CLIENT_ID`,
  `GMAIL_CLIENT_SECRET`, `GMAIL_REDIRECT_URI` o `CORREO_CIFRADO_LLAVE`, o la llave no es de 32 bytes en base64.
- **Error `redirect_uri_mismatch` en Google**: `GMAIL_REDIRECT_URI` no es idéntica a la registrada en el paso 1.4.
- **Desconectar**: en **Contratos → Correos → Desconectar** se revoca el permiso en Google; las alertas existentes se conservan.
