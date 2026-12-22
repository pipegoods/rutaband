#!/usr/bin/env bash
# Crea la clave local con la que se firman la app del teléfono y la de la pulsera.
# Ambas comparten paquete y certificado. Nunca se versiona.
set -euo pipefail
dir="$(cd "$(dirname "$0")/.." && pwd)/signing"
[ -e "$dir/private.pem" ] && { echo "Ya existe una clave en $dir; no se sobrescribe."; exit 0; }
umask 077; mkdir -p "$dir"
pass=$(openssl rand -hex 24)
openssl req -newkey rsa:2048 -nodes -keyout "$dir/private.pem" -x509 -days 10950 \
  -out "$dir/certificate.pem" -subj "/CN=RutaBand" 2>/dev/null
openssl pkcs12 -export -inkey "$dir/private.pem" -in "$dir/certificate.pem" \
  -name rutaband -out "$dir/rutaband.p12" -passout "pass:$pass"
printf 'password=%s\n' "$pass" > "$dir/signing.properties"
echo "Clave creada en $dir. Haz una copia de seguridad: sin ella no podrás actualizar la app."
