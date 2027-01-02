#!/usr/bin/env bash
# Takes the pictures of the website and the guide from another pre-release, such as: website/take-pictures.sh pictures-8
# It writes its name and the hash of each picture into website/pictures.txt, and its name into the pages. It needs the GitHub CLI.
set -euo pipefail
cd "$(dirname "$0")/.."
tag="${1:?Name a pre-release with pictures, such as pictures-8}"
list=website/pictures.txt
new="$(mktemp)"
trap 'rm -f "$new"' EXIT

assets="$(gh release view "$tag" --repo AstralJaeger/Raureif --json assets --jq '.assets[] | .name + " " + (.digest | ltrimstr("sha256:"))')"
missing=()
{
  grep '^#' "$list"
  echo "$tag"
  while read -r name; do
    hash="$(awk -v name="$name" '$1 == name { print $2 }' <<< "$assets")"
    if [[ -n "$hash" ]]; then echo "$hash $name"; else missing+=("$name"); fi
  done < <(grep -v '^#' "$list" | awk 'NF == 2 { print $2 }')
} > "$new"

if [[ "${#missing[@]}" -gt 0 ]]; then
  echo "$tag does not have: ${missing[*]}" >&2
  echo "title-readme.jpg is not made on GitHub. Upload the last one again, see wiki/dev/taking-pictures.md." >&2
  exit 1
fi
cp "$new" "$list"
# It fails if a picture is new and its page does not show it yet.
./gradlew -PwithoutBruecken updateWiki
