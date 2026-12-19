#!/usr/bin/env bash
# Construye la imagen del backend y la sube a Amazon ECR.
# Uso (desde CoorpoSanpedroBackend/):  ./deploy/ecr/publicar.sh
# Requiere: Docker corriendo y sesión de AWS activa (aws login / aws configure).
#   REGION=us-east-1  REPO=orbytek-backend  PLATAFORMA=linux/arm64 (t4g, Graviton) | linux/amd64 (t3)
set -euo pipefail

REGION="${REGION:-us-east-1}"
REPO="${REPO:-orbytek-backend}"
PLATAFORMA="${PLATAFORMA:-linux/arm64}"

cd "$(dirname "$0")/../.."
CUENTA="$(aws sts get-caller-identity --query Account --output text)"
REGISTRO="$CUENTA.dkr.ecr.$REGION.amazonaws.com"
VERSION="$(git rev-parse --short HEAD)$(git diff --quiet || echo -mod)"

# Repositorio (solo la primera vez): escaneo de vulnerabilidades y se guardan las últimas 10 imágenes
if ! aws ecr describe-repositories --region "$REGION" --repository-names "$REPO" >/dev/null 2>&1; then
  echo "Creando el repositorio ${REPO} en ECR…"
  aws ecr create-repository --region "$REGION" --repository-name "$REPO" \
    --image-scanning-configuration scanOnPush=true --image-tag-mutability MUTABLE >/dev/null
  aws ecr put-lifecycle-policy --region "$REGION" --repository-name "$REPO" --lifecycle-policy-text \
    '{"rules":[{"rulePriority":1,"description":"Guardar las ultimas 10","selection":{"tagStatus":"any","countType":"imageCountMoreThan","countNumber":10},"action":{"type":"expire"}}]}' >/dev/null
fi

aws ecr get-login-password --region "$REGION" | docker login --username AWS --password-stdin "$REGISTRO"

echo "Construyendo ${REPO}:${VERSION} para ${PLATAFORMA}…"
docker buildx build --platform "$PLATAFORMA" \
  -t "$REGISTRO/$REPO:$VERSION" -t "$REGISTRO/$REPO:latest" --push .

echo
echo "Imagen publicada:"
echo "  $REGISTRO/$REPO:$VERSION"
echo "  $REGISTRO/$REPO:latest"
echo "En la EC2 (deploy/ec2/.env): IMAGEN_BACKEND=$REGISTRO/$REPO:latest y luego ./actualizar.sh"
