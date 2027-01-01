#!/usr/bin/env bash
# Builds the website for players and pack makers.
#
#   website/build.sh          into build/website/site
#   website/build.sh serve    and shows it at http://localhost:8000 until you stop it
#
# To publish it somewhere else than at its usual address, name that: WEBSITE_ADDRESS=https://astraljaeger.github.io/Raureif/
#
# It needs Java 21 and Python 3.12 or newer. Everything else is downloaded with a fixed hash. If `python3` is older, name another
# one: PYTHON=python3.12 website/build.sh
set -euo pipefail
cd "$(dirname "$0")/.."
build=build/website

./gradlew -PwithoutBruecken ${WEBSITE_ADDRESS:+"-PwebsiteAddress=$WEBSITE_ADDRESS"} websitePages websitePictures
cp -R "$build/pictures" "$build/docs/pictures"

"${PYTHON:-python3}" -c 'import sys; sys.exit(sys.version_info < (3, 12) and "This needs Python 3.12 or newer")'
"${PYTHON:-python3}" -m venv --clear "$build/python"
"$build/python/bin/pip" install --quiet --disable-pip-version-check --require-hashes --only-binary :all: -r website/requirements.txt

# Strict, so a link to a page or a heading that is not there stops it.
"$build/python/bin/zensical" build --clean --strict --config-file "$build/zensical.toml"

# Nobody who reads here should be seen by somebody else. The links in the second line only name other pages.
foreign="$(grep -rhoE "<(script|img|source|iframe|link)[^>]*(src|srcset|href)=[\"']?https?://[^\"' >]+" "$build/site" --include='*.html' |
  grep -vE 'rel="?(canonical|prev|next)\b' || true)$(grep -rhoE "(url\(|@import )[\"']?https?://[^\"')]+" "$build/site" --include='*.css' || true)"
if [[ -n "$foreign" ]]; then
  echo "The website loads something from another server:" >&2
  sort -u <<< "$foreign" >&2
  exit 1
fi
echo "The website is in $build/site"

if [[ "${1:-}" == serve ]]; then
  "$build/python/bin/python" -m http.server --directory "$build/site" 8000
fi
