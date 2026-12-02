#!/usr/bin/env bash
# Copies the Kuzey Arcade website into app/www so Capacitor can bundle it into the app.
# Leaves out things that are not part of the website (Minecraft mods, the app folder itself).
set -euo pipefail
cd "$(dirname "$0")"
rm -rf www && mkdir www
(cd .. && tar cf - \
  --exclude='./.git' --exclude='./.github' --exclude='./app' \
  --exclude='./unstable-freeplay' --exclude='./kuzeycraft-plugin' \
  --exclude='*.mcworld' --exclude='*.mcaddon' --exclude='*.jar' \
  --exclude='./README.md' --exclude='*.sql' .) | (cd www && tar xf -)
echo "www: $(du -sh www | cut -f1)"
