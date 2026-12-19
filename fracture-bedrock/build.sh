#!/bin/sh
# Builds dist/Fracture-Bedrock-Server.zip (a ready-to-run Bedrock server folder)
# and dist/Fracture-SMP.mcaddon (the add-on alone, for a single-player or hosted world).
set -e
cd "$(dirname "$0")"
rm -rf dist && mkdir -p dist/Fracture-Bedrock-Server
cp -r server/. dist/Fracture-Bedrock-Server/
mkdir -p dist/Fracture-Bedrock-Server/behavior_packs dist/Fracture-Bedrock-Server/resource_packs
cp -r packs/Fracture_BP dist/Fracture-Bedrock-Server/behavior_packs/
cp -r packs/Fracture_RP dist/Fracture-Bedrock-Server/resource_packs/
(cd dist && zip -qr Fracture-Bedrock-Server.zip Fracture-Bedrock-Server)
(cd packs && zip -qr ../dist/Fracture-SMP.mcaddon Fracture_BP Fracture_RP)
rm -rf dist/Fracture-Bedrock-Server
ls -l dist
