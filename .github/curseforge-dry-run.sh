#!/usr/bin/env bash
# Shows what a release of each mod would send to CurseForge, and tries what can go wrong. It needs no token and sends nothing.
#
#   .github/curseforge-dry-run.sh [options for Gradle]
#
# It runs the real steps of the job "curseforge" in release.yml, with stand-ins for `curl` and `gh`. It needs `jq`.
set -euo pipefail
cd "$(dirname "$0")/.."
./gradlew "$@" --quiet curseForgeUploads

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir "$work/bin" "$work/answers"

# The script of a step, by its name.
step() {
  awk -v name="      - name: $1" '
    $0 == name { found = 1; next }
    found && /^      - / { exit }
    found && /^        [^ ]/ { inside = ($0 == "        run: |"); next }
    found && inside { print substr($0, 11) }' .github/workflows/release.yml > "$work/$2.sh"
  [[ -s "$work/$2.sh" ]] || { echo "release.yml has no step \"$1\"" >&2; exit 1; }
}
step "Wait for the release on GitHub" wait
step "Look for earlier uploads" before
step "Upload" upload
# The next try trusts this step, so it may only run after a clear no.
grep -A1 -xF '      - name: Nothing has arrived' .github/workflows/release.yml |
  grep -qxF "        if: failure() && steps.upload.outputs.refused == 'true'" || { echo "\"Nothing has arrived\" runs too often" >&2; exit 1; }

# Writes down what it was asked to send, and answers what the test wants.
cat > "$work/bin/curl" << 'END'
#!/usr/bin/env bash
while [[ $# -gt 0 ]]; do
  case "$1" in
    --output) output="$2"; shift ;;
    -H) [[ "$(cat "${2#@}")" == "X-Api-Token: not a token" ]] || exit 99; shift ;;
    -F) case "$2" in metadata=*) metadata="${2#metadata=<}" ;; file=*) file="${2#file=@}" ;; esac; shift ;;
    --max-time | --write-out) shift ;;
    https://*) url="$1" ;;
  esac
  shift
done
{ echo "POST $url"; echo "file: ${file##*/}"; echo "metadata: $(cat "$metadata")"; } > "$SENT"
printf '%s' "$ANSWER" > "$output"
printf '%s' "$CODE"
exit "$EXIT"
END
# Answers from files, and lets jq do the rest, as the real one does.
cat > "$work/bin/gh" << 'END'
#!/usr/bin/env bash
for argument; do
  case "$argument" in
    */workflows/release.yml/runs) file=runs ;;
    */jobs\?*) file=jobs ;;
    */approvals) file=approvals ;;
  esac
  [[ "${last:-}" != --jq ]] || filter="$argument"
  last="$argument"
done
jq -c -r "$filter" "$ANSWERS/$file.json"
END
# So that nobody has to wait for a test that goes wrong.
printf '#!/bin/sh\nexit 1\n' > "$work/bin/sleep"
chmod +x "$work/bin/"*

export PATH="$work/bin:$PATH" SENT="$work/sent" ANSWERS="$work/answers" RUNNER_TEMP="$work" GITHUB_OUTPUT="$work/output" \
  GITHUB_STEP_SUMMARY="$work/summary" GITHUB_REPOSITORY=o/r GITHUB_RUN_ID=1 GITHUB_RUN_ATTEMPT=9 GITHUB_SHA=this TAG=kern/v1 \
  CURSEFORGE=1 CURSEFORGE_TOKEN="not a token" EXIT=0 CODE=200 ANSWER='{"id": 20402}'

run() {
  rm -f "$SENT"
  : > "$GITHUB_OUTPUT"
  : > "$GITHUB_STEP_SUMMARY"
  (cd "$work" && bash -eo pipefail "$1.sh") > "$work/log" 2>&1
}

mkdir -p "$work/release"
count=0
for upload in build/workflows/curseforge/*.json; do
  cp "$upload" "$work/release/curseforge.json"
  JAR="$work/$(jq -r .file "$upload")"
  export JAR
  echo "jar" > "$JAR"
  run upload || { cat "$work/log"; exit 1; }
  echo "== $(basename "$upload" .json)"
  cat "$SENT"
  # No mod twice, and a Brücke needs Kern and the other mod.
  jq -e --arg module "$(basename "$upload" .json)" '[.metadata.relations.projects[]?] as $all
    | ($all | map(.slug) | length == (unique | length))
      and (($module | startswith("bruecke-") | not) or ($all | map(select(.type == "requiredDependency")) | length >= 2))' \
    "$upload" > /dev/null || { echo "The relations of $upload are wrong" >&2; exit 1; }
  count=$((count + 1))
done
[[ "$count" -gt 0 ]]

echo "== What can go wrong"
problems=0
# <what> <step> <ok or stops> [a line that must be in the outputs]
expect() {
  local result=ok
  run "$2" || result=stops
  if [[ "$result" != "$3" ]] || { [[ -n "${4:-}" ]] && ! grep -qx "$4" "$GITHUB_OUTPUT"; } || { [[ -z "${4:-}" ]] && [[ -s "$GITHUB_OUTPUT" ]]; }; then
    echo "WRONG: $1: $result, $(tr '\n' ' ' < "$GITHUB_OUTPUT")"
    cat "$work/log"
    problems=$((problems + 1))
  else
    echo "right: $1: $result${4:+, $4}"
  fi
}

EXIT=0 CODE=400 ANSWER='{"errorCode":1021,"errorMessage":"no"}' expect "CurseForge says no" upload stops refused=true
EXIT=7 CODE=000 ANSWER='' expect "no connection" upload stops refused=true
EXIT=28 CODE=000 ANSWER='' expect "no answer in time" upload stops
EXIT=0 CODE=500 ANSWER='<html>' expect "an error of CurseForge" upload stops
EXIT=0 CODE=408 ANSWER='' expect "CurseForge has waited too long" upload stops
EXIT=0 CODE=200 ANSWER='<html>' expect "an answer without an ID" upload stops

# <conclusion of Sign> <of GitHub release>
others() { jq -n --argjson sign "$1" --argjson github "$2" '{ jobs: [{ name: "Sign", conclusion: $sign }, { name: "GitHub release", conclusion: $github }] }' > "$ANSWERS/jobs.json"; }
others '"success"' '"success"'; expect "the release is there" wait ok
others '"failure"' '"skipped"'; expect "signing has failed" wait stops
grep -q 'There is no release' "$work/log" || problems=$((problems + 1))
others null null; expect "the release is not there yet" wait stops
if grep -q '::error' "$work/log"; then problems=$((problems + 1)); fi

echo '{ "workflow_runs": [{ "id": 1 }] }' > "$ANSWERS/runs.json"
# <comment of each approval> then for each try: <time> <commit> <status of Upload> <its conclusion> <conclusion of "Nothing has arrived">
tries() {
  jq -n --arg comment "$1" '[{ state: "approved", comment: $comment }]' > "$ANSWERS/approvals.json"
  shift
  jq -n --args '{ jobs: [$ARGS.positional | to_entries[] | .key as $key | .value | split(" ") | { name: "CurseForge", run_id: 1,
    run_attempt: ($key + 1), started_at: .[0], head_sha: .[1], html_url: "try \($key + 1)", steps: [
      { name: "Upload", status: .[2], conclusion: (.[3] | if . == "null" then null else . end) },
      { name: "Nothing has arrived", status: "completed", conclusion: .[4] }] }] }' -- "$@" > "$ANSWERS/jobs.json"
}
# Changes the steps of these tries.
steps() { jq "$1" "$ANSWERS/jobs.json" > "$work/changed.json" && mv "$work/changed.json" "$ANSWERS/jobs.json"; }
tries ""; expect "the first try" before ok
echo '{ "workflow_runs": [] }' > "$ANSWERS/runs.json"
tries "" "1 this completed failure skipped"; expect "nobody knows, and the list of runs is empty" before stops
echo '{ "workflow_runs": [{ "id": 1 }] }' > "$ANSWERS/runs.json"
tries "" "1 this completed success skipped"; expect "already there" before ok "done=true"
tries "" "1 this completed failure success"; expect "refused before" before ok
tries "" "1 this completed skipped skipped"; expect "stopped before the upload" before ok
tries "" "1 this completed failure skipped"; expect "nobody knows" before stops
tries "" "1 this in_progress null skipped"; expect "the computer was lost during the upload" before stops
tries "" "1 other completed success skipped"; expect "uploaded from another commit" before stops
tries "upload-again" "1 this completed failure skipped"; expect "another comment" before stops
tries "" "1 this completed failure success"; steps '.jobs[].steps |= .[:1]'; expect "the list of steps is not complete" before stops
tries "" "1 this completed failure success"; steps '.jobs[].steps = []'; expect "a job that has never begun" before ok
tries "Please upload again" "1 this completed failure skipped"; expect "nobody knows, but the maintainer does" before ok
tries "upload again" "1 this completed failure skipped" "2 this completed failure skipped"; expect "one answer for two tries" before stops
tries "upload again" "1 this completed failure skipped" "1 this completed failure skipped"; expect "the same try, listed twice" before ok

[[ "$problems" == 0 ]] || { echo "$problems of them went wrong"; exit 1; }
