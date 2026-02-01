#!/bin/sh
# Replace env vars in config.json
echo "Updating config.json with environment variables..."
envsubst < /usr/share/nginx/html/assets/config.json > /usr/share/nginx/html/assets/config.tmp.json && mv /usr/share/nginx/html/assets/config.tmp.json /usr/share/nginx/html/assets/config.json
