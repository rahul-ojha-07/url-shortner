#!/bin/sh
set -eu
origin=${API_URL:-http://localhost:8080}
origin=${origin%/}
if ! printf '%s' "$origin" | grep -Eq '^https?://([A-Za-z0-9.-]+|\[[0-9A-Fa-f:]+\])(:[0-9]+)?$' || [ "$(printf '%s' "$origin" | wc -l)" -ne 0 ]; then
    echo "API_URL must be an HTTP(S) origin without a path" >&2
    exit 1
fi
printf '{"apiUrl":"%s"}\n' "$origin" > /usr/share/nginx/html/assets/config.json
