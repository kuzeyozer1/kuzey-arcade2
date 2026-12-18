#!/bin/sh
# Linux: ./start.sh  (the Bedrock server only runs on Windows and Ubuntu Linux)
cd "$(dirname "$0")"
if [ ! -f bedrock_server ]; then
  echo "The Bedrock server is downloaded from minecraft.net the first time."
  echo "By using it you agree to the Minecraft EULA (https://aka.ms/MinecraftEULA) and Privacy Policy."
  printf "Do you agree? Type Y and press Enter: "
  read agree
  if [ "$agree" != "Y" ] && [ "$agree" != "y" ]; then echo "You need to agree to run the server."; exit 1; fi
  url=$(curl -fsS https://net-secondary.web.minecraft-services.net/api/v1.0/download/links | tr '{' '\n' | grep serverBedrockLinux\" | sed 's/.*"downloadUrl":"\([^"]*\)".*/\1/')
  echo "Downloading $url"
  curl -fL -A "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36" -o /tmp/bedrock-server.zip "$url" || exit 1
  unzip -qn /tmp/bedrock-server.zip -d . && rm /tmp/bedrock-server.zip
fi
echo "Starting the server... Type stop to stop it."
LD_LIBRARY_PATH=. ./bedrock_server
