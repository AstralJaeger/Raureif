#!/usr/bin/env bash
# Compares build/rpt/site, which `./gradlew rpt` makes, with the pack that players have now. Fails if it is different but has the same
# version, or if it would change the land of their world.
set -euo pipefail
cd "$(dirname "$0")/.."
new=build/rpt/site
address="${1:-https://raureif.astraljaeger.dev/rpt}"
old="$(mktemp -d)"
trap 'rm -rf "$old"' EXIT

code="$(curl --silent --show-error --location --retry 3 --output "$old/pack.toml" --write-out '%{http_code}' "$address/pack.toml")"
if [[ "$code" == 404 ]]; then
  echo "There is no published pack yet."
  exit 0
fi
[[ "$code" == 200 ]] || { echo "::error::$address/pack.toml answers with $code"; exit 1; }
if cmp -s "$old/pack.toml" "$new/pack.toml"; then
  echo "The pack is the same as the published one."
  exit 0
fi

version() { sed -n 's/^version = "\(.*\)"$/\1/p' "$1/pack.toml"; }
before="$(version "$old")"
after="$(version "$new")"
if [[ "$before" == "$after" ]]; then
  echo "::error::The pack has changed, but is still version $after. Raise rpt/version.txt, so that a report says which one it is about."
  exit 1
fi
if [[ "${before%%.*}" == "${after%%.*}" ]]; then
  for mod in weite terralith tectonic lithostitched; do
    curl --fail --silent --show-error --location --retry 3 --output "$old/$mod.pw.toml" "$address/mods/$mod.pw.toml"
    cmp -s "$old/$mod.pw.toml" "$new/mods/$mod.pw.toml" ||
      { echo "::error::$mod has changed, which can leave cliffs in the test world. Only a new world may do that: $((${after%%.*} + 1)).1"; exit 1; }
  done
fi
echo "Players get version $after instead of $before."
