#!/usr/bin/env bash
# Writes the newest release of each of our mods into rpt/raureif.txt. It needs the GitHub CLI, and never takes a file from this computer.
set -euo pipefail
cd "$(dirname "$0")"
repo=AstralJaeger/Raureif
folder="$(mktemp -d)"
trap 'rm -rf "$folder"' EXIT

tags="$(gh api --paginate "repos/$repo/releases?per_page=100" --jq '.[] | select(.draft | not) | .tag_name')"
missing=()
{
  grep '^#' raureif.txt
  while read -r mod version hash; do
    # The land of the test world must stay as it is. For a new world, write "missing" behind it first.
    if [[ "$mod" != weite || "$version" == missing ]]; then
      tag="$(grep -m 1 "^$mod/v" <<< "$tags" || true)"
      if [[ -z "$tag" ]]; then
        missing+=("$mod")
        version=missing hash=
      else
        version="${tag#"$mod/v"}"
        file="raureif_${mod//-/_}-$version.jar"
        gh release download "$tag" --repo "$repo" --pattern "$file" --dir "$folder" >&2
        gh attestation verify "$folder/$file" --repo "$repo" --source-ref "refs/tags/$tag" \
          --signer-workflow "$repo/.github/workflows/release.yml" >&2
        hash="$(shasum -a 512 "$folder/$file" | cut -d ' ' -f 1)"
      fi
    fi
    printf '%-15s %-24s %s\n' "$mod" "$version" "$hash" | sed 's/ *$//'
  done < <(grep -v '^#' raureif.txt)
} > "$folder/raureif.txt"
cp "$folder/raureif.txt" raureif.txt

if [[ "${#missing[@]}" -gt 0 ]]; then
  echo "Not released yet: ${missing[*]}. Until then, the pack cannot be published." >&2
  exit 1
fi
echo "All mods are there. If something has changed, raise rpt/version.txt."
