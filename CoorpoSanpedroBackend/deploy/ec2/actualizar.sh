#!/usr/bin/env bash
# En la EC2: descarga la última imagen del backend desde ECR y la reinicia.
# La instancia necesita un rol IAM con la política AmazonEC2ContainerRegistryReadOnly (sin llaves en el servidor).
set -euo pipefail
cd "$(dirname "$0")"
# Solo se lee IMAGEN_BACKEND (el .env es para Docker, no se ejecuta como script)
IMAGEN_BACKEND="$(grep -E '^IMAGEN_BACKEND=' .env | cut -d= -f2- | tr -d '"[:space:]')"
: "${IMAGEN_BACKEND:?Falta IMAGEN_BACKEND en .env}"
REGISTRO="${IMAGEN_BACKEND%%/*}"
REGION="$(echo "$REGISTRO" | cut -d. -f4)"
aws ecr get-login-password --region "$REGION" | docker login --username AWS --password-stdin "$REGISTRO"
docker compose pull backend
docker compose up -d
docker image prune -f >/dev/null
docker compose ps
