#!/usr/bin/env sh
# Starts a server with the modpack "Raureif: Public Test". Before that, it takes the newest version of the pack. Help: @address@
cd "$(dirname "$0")" || exit 1

java="$(java -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p')"
if [ "${java:-0}" -lt 21 ]; then
  echo "This needs Java 21, for example from https://adoptium.net. Here, it is ${java:-missing}."
  exit 1
fi

java -cp packwiz-installer.jar link.infra.packwiz.installer.Main -g -s server @address@pack.toml ||
  echo "The update did not work. If there is an older version of the pack, the server starts with that."

# The update brings this file, and another one if the pack needs another NeoForge.
neoforge="$(ls neoforge-*-installer.jar 2> /dev/null | sed 's/^neoforge-\(.*\)-installer\.jar$/\1/')"
[ -n "$neoforge" ] || { echo "The pack is not here yet. Try again when the website can be reached."; exit 1; }
folder="libraries/net/neoforged/neoforge/$neoforge"
if [ ! -f "$folder/unix_args.txt" ]; then
  java -jar "neoforge-$neoforge-installer.jar" --installServer || { rm -rf "$folder"; exit 1; }
fi

# At the first start, Minecraft writes eula.txt and stops. Only you can agree to that.
exec java @user_jvm_args.txt "@$folder/unix_args.txt" nogui "$@"
