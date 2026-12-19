# Configuración de la empresa — diseño

Fecha: 2026-12-16 · Aprobado por: pendiente

## Intención

Un lugar único, **Configuración** en la barra lateral, con la identificación de la empresa que usa la
plataforma, su marca y los cargos del personal. Está organizada en pestañas: **Empresa** y **Cargos** en esta
parte, y **Permisos** en la parte 2. Sirve para:

- que el panel se vea con la identidad de la empresa: dos colores y logo;
- tener los datos de identificación guardados y listos para usarlos más adelante en documentos que genere la
  plataforma (cotizaciones, actas, carnés, etc.), sin volver a escribirlos.

Si la empresa cambia de dirección, de representante o de colores, se actualiza aquí una vez.

## Metas / no metas / anti-metas

- **Metas:** guardar y editar los datos de la empresa; aplicar los colores y el logo al panel, incluido el login.
- **No metas, por ahora:** permisos por módulo dinámicos. Son la **parte 2**, con su propio diseño, porque
  cambian cómo el backend autoriza cada petición y cómo se migran los 4 roles de administrador actuales. Tampoco
  entra usar los datos en documentos generados; eso vendrá después y leerá de esta tabla.
  Tampoco se cambian los colores de la app móvil ni se manejan varias empresas.
- **Anti-metas:**
  - que un color mal elegido deje la barra ilegible;
  - que el login o el panel parpadeen con los colores viejos al cargar;
  - que alguien que no sea Super Admin pueda cambiar la identidad de la empresa.

## Enfoques considerados

1. **Tabla de empresa con un solo registro (elegido).** Columnas tipadas y validadas. Igual al patrón de
   `ConfigFinanzas`. Agregar un campo nuevo requiere una columna.
2. Tabla clave-valor. Flexible pero sin tipos ni validación, y difícil de usar en documentos. Descartado.
3. Archivo de configuración o variables de entorno. No se puede editar desde el panel. Descartado.

## Decisiones

- **Datos (tabla `configuracion_empresa`, fila única id=1):**
  - **Identificación:** razón social *, NIT * (con dígito de verificación), nombre comercial (el que se
    muestra en el panel), dirección, ciudad, teléfono, correo, sitio web.
  - **Representante legal:** nombre, tipo y número de documento, cargo. Este último por defecto es
    "Representante legal", pero se puede cambiar, por ejemplo a "Gerente".
  - **Marca:** color principal y color de la barra lateral en hexadecimal, y logo como imagen PNG, JPG, WEBP o
    SVG de hasta 2 MB, guardada en S3.
- **Valores iniciales:** nombre comercial **"Alpha Digital"** (reemplaza a "Orbytek Operativo" en la barra, el
  login y el título de la pestaña), color principal `#C0392B` y barra `#2D1B0E` (el café oscuro actual de la barra). Sin logo hasta que se suba
  desde Configuración.
- **Pestaña Cargos:**
  - Lista paginada de los cargos del personal con nombre, descripción, si está activo y cuántos trabajadores
    lo tienen.
  - Permite crear, editar y activar o desactivar, usando la API `/api/roles` que ya existe.
  - No se puede eliminar un cargo asignado a algún trabajador; solo desactivarlo.
  - Los roles de acceso al sistema (SUPER_ADMIN, ADMIN_*, TRABAJADOR, ENCARGADO_PLANTA) no se muestran ni se
    editan aquí; quedan para la parte 2.
  - Solo SUPER_ADMIN edita.
- **Permisos:**
  - Leer los datos completos: cualquier administrador.
  - Editar y subir el logo: **solo SUPER_ADMIN**. Los demás ven la página en modo lectura.
  - Una lectura **pública** devuelve solo la marca (nombre comercial, colores, URL del logo), porque el login la
    necesita antes de autenticar. Nunca incluye NIT, dirección ni representante.
- **Aplicación de colores:**
  - Al cargar, la web reemplaza `--color-primary` (botones y acentos) y `--color-sidebar` (fondo de la barra, en degradado) con los
    colores guardados. `--color-dark-brown` sigue siendo el color de los títulos. Eso cambia
    todo el panel.
  - Los colores se guardan en el navegador (`localStorage`) y se aplican antes de pintar, para evitar el
    parpadeo.
  - El texto de la barra elige automáticamente blanco u oscuro según el contraste con el fondo.
  - En el formulario hay una **vista previa en vivo** de la barra y un botón, y un aviso si el contraste del
    color principal sobre blanco o del texto sobre la barra es bajo (menos de 4,5:1).
- **Logo:**
  - Reemplaza el cuadro de iniciales en la barra y aparece en el login.
  - Sin logo, se siguen mostrando las iniciales calculadas del nombre comercial.
  - La URL del logo se sirve firmada desde S3, como los demás archivos.
- **Bitácora:** cada cambio queda en el registro del backend con quién lo hizo y qué campos cambió, sin los
  valores.

## Qué queda a criterio de quien construye

- La distribución visual de la página: secciones "Empresa", "Representante legal" y "Marca", con la vista
  previa al lado de los colores.
- Los nombres exactos de los DTO y endpoints, siguiendo el estilo del proyecto (`/api/configuracion/empresa`,
  `/api/configuracion/marca`).
