#!/usr/bin/env bash
# Looks for known vulnerabilities in the files of a release and in the tools that have built them, and fails from "high" on.
#
#   .github/scan.sh <folder>    the folder has jars, SBOMs (*-cyclonedx.json) and lists of tools (gradle.lockfile)
#
# It asks the database at https://osv.dev, which needs no account. It sends names and versions of libraries, no files. Exceptions
# are in osv-scanner.toml, each with a reason and an end. It needs `curl` and `jq`.
set -euo pipefail
folder="${1:?Which folder?}"
config="$(cd "$(dirname "$0")/.." && pwd)/osv-scanner.toml"

version=2.8.1
case "$(uname -s) $(uname -m)" in
  "Linux x86_64") system=linux_amd64 hash=57f5f728d1d2e5fe74c38e9e900d3ce707316b206360cfc3a798eb997d183b1f ;;
  "Darwin arm64") system=darwin_arm64 hash=93c32a5854767fe0d99a5065ee082d9d9f62a20499b3dae2d0d7d21e62d84fe5 ;;
  *) echo "There is no scanner for this computer in $0" >&2; exit 2 ;;
esac
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
curl -fsSL -o "$work/osv-scanner" "https://github.com/google/osv-scanner/releases/download/v$version/osv-scanner_$system"
shasum -a 256 -c - <<< "$hash  $work/osv-scanner"
chmod +x "$work/osv-scanner"

# The scanner looks into jars, and into jars inside of them, but only knows an SBOM by the end of its name.
mkdir "$work/files"
cp -R "$folder" "$work/files/"
find "$work/files" -name '*-cyclonedx.json' -exec sh -c 'mv "$1" "${1%-cyclonedx.json}.cdx.json"' _ {} \;
status=0
"$work/osv-scanner" scan source --config "$config" --x-plugins artifact --no-resolve --all-packages --format json --recursive \
  "$work/files" > "$work/found.json" 2> "$work/log" || status=$?
# 1 means that it has found something. It does not know from where on that is too much.
if [[ "$status" -gt 1 ]]; then
  cat "$work/log"
  echo "::error::The scanner did not work"
  exit 1
fi

jq -r '[.results[].packages[]] | "\(map(.package | "\(.name) \(.version)") | unique | length) libraries looked up"' "$work/found.json"
# Without a number, nobody knows how bad it is.
jq -r '[.results[].packages[] | .package as $package | .groups[]?
    | {library: "\($package.name) \($package.version)", id: .ids[0], severity: (.max_severity // "")}]
  | unique[] | "\(if .severity == "" or (.severity | tonumber) >= 7 then "HIGH" else "lower" end)\t\(.severity)\t\(.library)\thttps://osv.dev/\(.id)"' \
  "$work/found.json" | tee "$work/found.txt"
if grep -q '^HIGH' "$work/found.txt"; then
  echo "::error::There are known vulnerabilities. Update the library, or write into osv-scanner.toml why it does no harm."
  exit 1
fi
