# Permisos por módulo con perfiles de acceso — diseño

Fecha: 2026-12-16 · Aprobado por: pendiente · Parte 2 de Configuración

## Intención

Que el acceso al panel se asigne de forma dinámica, sin tocar código. Cada persona de oficina recibe un **perfil
de acceso** (por ejemplo "Gerente", "Contabilidad" o "Logística") que define **qué módulos tiene**. Un módulo se
tiene completo o no se tiene: si no lo tiene, ni siquiera aparece en la barra lateral.

Hoy, quien entra al panel ve todo. Además, no hay forma desde la interfaz de darle acceso a alguien: cada
trabajador recibe el rol TRABAJADOR, que no entra al panel, y solo el Super Admin inicial tiene acceso.

## Metas / no metas / anti-metas

- **Metas:**
  - Crear perfiles marcando qué módulos incluyen.
  - Asignar un perfil a una persona registrada en Trabajadores.
  - Que el backend haga cumplir los permisos en cada petición.
  - Que la barra lateral muestre solo los módulos del perfil.
- **No metas:**
  - Niveles dentro de un módulo (ver contra gestionar) y permisos por acción ("aprobar", "pagar"). Las reglas especiales que ya existen se mantienen, como aprobar
    compras sobre el tope, que sigue siendo solo del Super Admin.
  - Permisos por planta.
  - Cambiar la app móvil (encargadas y trabajadores).
- **Anti-metas:**
  - que alguien vea o cambie datos de un módulo sin permiso, aunque llame la API directamente;
  - que alguien se dé más permisos a sí mismo;
  - que el Super Admin pierda acceso;
  - que un módulo filtre datos sensibles de otro, como la cuenta bancaria del personal.

## Enfoques considerados

1. **Permisos por cargo.** Mezcla el puesto con el acceso, y un cambio a un cargo afecta a todos los que lo
   tienen. Descartado.
2. **Módulos asignados persona por persona.** Flexible, pero cada cambio general obliga a editar a todos.
   Descartado.
3. **Perfiles de acceso asignados a la persona (elegido).** El paquete de permisos se define una vez y se
   reutiliza. El cargo sigue siendo el puesto de trabajo.

Granularidad elegida por el usuario: **módulo completo, sí o no**. Se descartó "Ver / Gestionar" por más complejo
de lo necesario, y "por acción" por tener decenas de casillas.

## Decisiones

### Módulos y rutas de la API

| Módulo | Rutas (todas sus operaciones) |
|---|---|
| Asistencia | `/api/asistencia/**` (incluye verificación) |
| Trabajadores | `/api/personal/**` (incluye biometría y documentos) |
| Plantas | `/api/plantas/**`, `/api/areas/**`, `/api/turnos/**`, `/api/encargados/**` |
| Contratos | `/api/contratos/**`, `/api/clientes/**`, `/api/correo/**` |
| Finanzas | `/api/finanzas/**` |
| Configuración | `/api/configuracion/empresa/**`, `/api/configuracion/cargos/**` |

- **Resumen** es la página de inicio. Lo ve cualquier usuario del panel, y cada tarjeta aparece solo si la persona
  tiene el módulo del que viene.
- **Catálogos compartidos** (solo GET, para cualquier usuario del panel), porque un módulo los necesita para
  sus formularios:
  - `GET /api/plantas`, `/api/areas`, `/api/turnos` (listas);
  - `/api/bancos`, `/api/tipos-cuenta-bancaria`, `GET /api/roles`;
  - una lista nueva y liviana `GET /api/personal/opciones?tipo=` con solo id, nombre y cargo. El selector de
    Responsable de Contratos pasa a usarla.
- **Reglas que se mantienen solo para Super Admin, sin importar el perfil:**
  - `/api/usuarios/**` y el cambio de contraseña de otra persona;
  - conectar, desconectar y revisar el correo;
  - aprobar compras sobre el tope;
  - **todo lo de Permisos** (crear perfiles y asignarlos).

  Así nadie puede subirse permisos a sí mismo, aunque tenga el módulo Configuración.

### Datos

- Tabla nueva `perfiles_acceso`: id, nombre (único sin importar mayúsculas), descripción y activo.
- Tabla `perfil_modulos`: perfil y módulo. Un módulo que no aparece no se tiene.
- La tabla `usuarios` gana `perfil_acceso_id`, que puede ser nulo.

### Quién entra al panel

- El **Super Admin** siempre, con todo. Su rol no se edita desde Permisos.
- Un usuario **activo** con un perfil **activo**, si su ficha de trabajador está activa.
- Los roles viejos ADMIN_LOGISTICA, ADMIN_PRENSA y ADMIN_ADMINISTRATIVO se migran al arrancar, una sola vez:
  - se crea el perfil **"Administración"**, con todos los módulos menos Configuración;
  - se asigna a quienes tengan esos roles.

  Esas personas conservan el acceso que tenían, salvo Configuración.
- Al desactivar un perfil, o quitárselo a una persona, el acceso se pierde **en la siguiente petición**, porque
  el usuario se vuelve a leer en cada una.

### Aplicación de permisos

- **Backend:**
  - El usuario expone una autoridad `MOD_<MODULO>` por cada módulo de su perfil. El Super Admin las tiene todas.
  - SecurityConfig exige `MOD_<MODULO>` en las rutas de cada módulo.
  - Lo que no esté en la tabla de rutas sigue siendo solo para el Super Admin. Así, una ruta nueva queda cerrada
    por defecto.
- **Web:**
  - `GET /api/cuenta/permisos` devuelve los módulos de la persona. La barra lateral muestra solo esos, más Resumen.
  - Entrar por URL a un módulo que no tiene la lleva a Resumen.

### Interfaz

- **Configuración → Permisos** (pestaña visible y editable solo para el Super Admin):
  - **Perfiles:** tabla paginada (nombre, módulos y número de personas). El editor es una casilla por módulo.
  - **Personas con acceso:** tabla paginada de trabajadores con usuario, perfil asignado y estado, más un
    buscador. Desde ahí se asigna o se quita el perfil.
- En **Trabajadores**, la ficha muestra el perfil de acceso en modo lectura.

### Bitácora

El registro del backend anota quién creó, editó o desactivó un perfil y quién asignó o quitó un perfil a quién,
con ids y sin datos personales.

## Qué queda a criterio de quien construye

- Los nombres de las clases y los DTO, siguiendo el estilo del proyecto.
- Cómo se comparte el permiso en la web (un contexto o hook `usePermisos`).
