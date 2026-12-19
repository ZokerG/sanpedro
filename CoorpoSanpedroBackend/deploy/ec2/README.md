# Desplegar el backend: ECR + EC2

```
Tu Mac ──(publicar.sh)──▶ ECR (imagen) ◀──(actualizar.sh)── EC2: Caddy (HTTPS) → backend → PostgreSQL (ya desplegada)
                                                              ▲
                                     Web en Amplify ──────────┘  https://<DOMINIO_API>/api
```

La EC2 no compila nada: descarga la imagen de ECR. Los secretos viven solo en el `.env` de la EC2.

---

## 1. Publicar la imagen en ECR (desde tu Mac)

Requisitos: Docker Desktop abierto y sesión de AWS (`aws login`).

```bash
cd CoorpoSanpedroBackend
./deploy/ecr/publicar.sh
```
- La primera vez crea el repositorio `orbytek-backend` (con escaneo de vulnerabilidades; guarda las últimas 10 imágenes).
- Por defecto construye para **ARM (Graviton, t4g)**, igual que tu Mac. Si la EC2 es t3 (Intel/AMD): `PLATAFORMA=linux/amd64 ./deploy/ecr/publicar.sh`.
- Al final imprime la URI: `<cuenta>.dkr.ecr.us-east-1.amazonaws.com/orbytek-backend:latest`.

## 2. Crear la EC2 (consola de AWS)

| Campo | Valor |
|---|---|
| AMI | **Ubuntu Server 24.04 LTS (64-bit Arm)** |
| Tipo | **t4g.small** (2 GB) |
| Red (VPC) | **La misma VPC de la base de datos** (más simple y seguro) |
| Disco | 20 GB gp3 |
| Par de llaves | El tuyo (para SSH) |
| Security group (entrada) | 22 → solo tu IP · 80 y 443 → 0.0.0.0/0. **No** abrir 8080 ni 5432 |
| Rol IAM (*IAM instance profile*) | Uno con la política **AmazonEC2ContainerRegistryReadOnly** (así la EC2 descarga de ECR sin llaves) |

Después: **Elastic IP** → asignarla a la instancia (la IP no cambia al reiniciar).

### Permitir que la EC2 llegue a la base
En el **security group de la base de datos** agregar una regla de entrada: PostgreSQL (5432) con origen
**el security group de la EC2** (si están en la misma VPC). Si la base es pública y está en otra red, el origen es
**la Elastic IP /32** de la EC2. Nunca 0.0.0.0/0.

Prueba desde la EC2 (antes de levantar el backend):
```bash
nc -zv <host-de-la-base> 5432     # "succeeded" = hay conexión
```

## 3. Preparar la EC2

```bash
ssh -i tu-llave.pem ubuntu@<IP_ELASTICA>

curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker ubuntu && newgrp docker
sudo snap install aws-cli --classic
mkdir -p ~/orbytek
```

Desde tu Mac, copiar solo los archivos de despliegue y la plantilla de variables:
```bash
cd CoorpoSanpedroBackend
scp -i tu-llave.pem deploy/ec2/docker-compose.yml deploy/ec2/Caddyfile deploy/ec2/actualizar.sh ubuntu@<IP_ELASTICA>:~/orbytek/
scp -i tu-llave.pem .env.example ubuntu@<IP_ELASTICA>:~/orbytek/.env
```

## 4. Variables de producción (en la EC2)

```bash
cd ~/orbytek && chmod 600 .env && nano .env
```

| Variable | Valor |
|---|---|
| `IMAGEN_BACKEND` | La URI que imprimió `publicar.sh` (`…/orbytek-backend:latest`) |
| `DOMINIO_API` | **Mientras no conectes tu dominio**: `<IP con guiones>.sslip.io`, p. ej. `54-12-34-56.sslip.io` |
| `DB_URL` `DB_DRIVER` `DB_USER` `DB_PASS` | RDS por IAM, sin contraseña: ver el bloque comentado en `.env.example` (`DB_USER=orbytek_app`, `DB_PASS` vacío) |
| `ADMIN_INICIAL_EMAIL` / `ADMIN_INICIAL_CLAVE` | Tu super administrador del primer arranque (clave de 12+ caracteres). Solo se usa si la base no tiene usuarios |
| `JWT_SECRET` | **Nuevo**: `openssl rand -base64 48` |
| `CORS_ORIGENES` / `APP_WEB_URL` | La URL de la web en Amplify, p. ej. `https://main.d1abc.amplifyapp.com` |
| `LOG_LEVEL_APP` | `INFO` |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | El JSON en una sola línea (`jq -c . cuenta.json`) |
| `MAIL_*`, `S3_*`, `GMAIL_*`, `CORREO_CIFRADO_LLAVE`, `OPENROUTER_API_KEY` | Los de producción |
| `HIK_HABILITADO` | `false` (ver “Lector de huella”) |

## 5. Levantar

```bash
cd ~/orbytek
./actualizar.sh

docker compose logs -f backend        # esperar "Started CoorpoSanpedroBackendApplication"
curl -i https://<DOMINIO_API>/api/auth/renovar -X POST   # 401 con certificado válido = todo bien
```
La primera vez el backend crea las tablas (`ddl-auto=update`), los roles y el super administrador de
`ADMIN_INICIAL_*`, y Caddy saca el certificado (tarda ~30 s). Entra a la web con ese correo, cambia la clave y borra
las dos variables `ADMIN_INICIAL_*` del `.env`.

## 6. Conectar la web (Amplify)

Amplify → la app → **Environment variables** → `NEXT_PUBLIC_API_URL=https://<DOMINIO_API>/api` → volver a desplegar.

---

## Publicar una versión nueva
```bash
# Mac
./deploy/ecr/publicar.sh
# EC2
cd ~/orbytek && ./actualizar.sh
```

## Cuando conectes tu dominio
1. En tu proveedor de DNS: registro **A** `api.tudominio.com` → la Elastic IP.
2. En la EC2: `DOMINIO_API=api.tudominio.com` en `.env` y `docker compose up -d caddy` (saca el certificado nuevo solo).
3. En Amplify: `NEXT_PUBLIC_API_URL=https://api.tudominio.com/api` y volver a desplegar.
4. Si la web también cambia de dominio: actualizar `CORS_ORIGENES` y `APP_WEB_URL` y `./actualizar.sh`.

## Operación
- Logs: `docker compose logs --tail=200 backend` (rotan solos, 5 × 20 MB).
- Reiniciar: `docker compose restart backend`.
- Respaldos: activar los snapshots automáticos de la base en AWS.

## Lector de huella (importante)
El backend se conecta al lector Hikvision por la red local de la oficina (192.168.x.x). Una EC2 no llega a esa IP,
así que se despliega con `HIK_HABILITADO=false` (las huellas del lector no entran) hasta conectar la oficina con AWS
(p. ej. VPN site-to-site o un agente en la oficina que reenvíe las marcas).

## Base de datos (RDS `orbytek-db`, us-east-2)
- Privada (sin IP pública); su security group `orbytek-db` solo deja entrar el 5432 desde el security group de la EC2.
- La app entra como `orbytek_app` **por IAM**: el rol `orbytek-backend-ec2` de la instancia tiene `rds-db:connect` solo para ese usuario,
  y el driver `aws-advanced-jdbc-wrapper` genera el token en cada conexión. No hay contraseña de base en el servidor.
- El administrador `orbytek_admin` (con contraseña) es solo para administrar. Desde DataGrip: conexión a `orbytek-db…rds.amazonaws.com`
  con **túnel SSH** por la EC2 (`ubuntu@<IP elástica>` con la llave `.pem`).
- Respaldo automático: 1 día (límite del plan gratuito). Antes de cambios grandes: snapshot manual en la consola de RDS.
