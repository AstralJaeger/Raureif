#!/usr/bin/env bash
# The settings of the repository on GitHub: labels, rules for branches and tags, discussions and the environment for releases.
#
#   .github/repository/setup.sh            lists what is different on GitHub, and changes nothing
#   .github/repository/setup.sh --apply    changes exactly that
#   .github/repository/setup.sh --offline  lists everything as for a new repository, without asking GitHub
#
# It needs `gh`, logged in as an administrator, and `jq`. It can run again at any time, such as after a new mod was added. With
# --apply, `main` only changes through pull requests with a green "All checks". So merge the ci.yml that has it first. In an
# emergency, an administrator can merge a pull request although it is red.
set -euo pipefail
cd "$(dirname "$0")/../.."

repo=AstralJaeger/Raureif
mode="${1:-list}"
case "$mode" in
  list | --apply | --offline) ;;
  *) sed -n '2,10p' "$0"; exit 2 ;;
esac
count=0

# Prints a change, and makes it with --apply: change <text> <arguments of gh api>
change() {
  local text="$1"
  shift
  count=$((count + 1))
  echo "  $text"
  if [[ "$mode" == --apply ]]; then gh api --silent "$@"; fi
}

# What GitHub has now, or the second argument if that does not exist: now <path> <default>
now() {
  local answer error
  if [[ "$mode" == --offline ]]; then echo "$2"; return; fi
  error="$(mktemp)"
  if answer="$(gh api --paginate "$1" 2> "$error")"; then
    echo "$answer"
  elif grep -q 'HTTP 404' "$error"; then
    echo "$2"
  else
    cat "$error" >&2
    rm -f "$error"
    return 1
  fi
  rm -f "$error"
}

labels() {
  cat << 'END'
status: triage|fbca04|Nobody has looked at it yet
status: needs info|d4c5f9|The reporter has to answer, or it is closed after 30 days
status: accepted|0e8a16|Confirmed or wanted
status: in progress|1d76db|A branch exists
status: declined|cccccc|Out of scope, with a reason
type: bug|d73a4a|Something is broken
type: feature|a2eeef|An idea for something new
type: balance|f9d0c4|Too hard, too easy or too slow
type: compatibility|bfdadc|Another mod does not work well with Raureif
type: docs|0075ca|Wiki, README or changelog
priority: high|b60205|Damages worlds or crashes at the start, so it comes first
END
  # One for each mod of the repository
  local file folder
  for file in */gradle.properties bruecken/*/gradle.properties; do
    grep -q '^mod_id=' "$file" || continue
    folder="$(dirname "$file")"
    echo "mod: ${folder/bruecken\//bruecke-}|c5def5|"
  done
}

echo "Labels"
current="$(now "repos/$repo/labels?per_page=100" '[]')"
while IFS='|' read -r name color description; do
  old="$(jq -c --arg name "$name" '.[] | select(.name == $name) | [.color, .description // ""]' <<< "$current")"
  if [[ -z "$old" ]]; then
    change "add \"$name\"" -X POST "repos/$repo/labels" -f name="$name" -f color="$color" -f description="$description"
  elif [[ "$old" != "$(jq -nc --arg color "$color" --arg text "$description" '[$color, $text]')" ]]; then
    change "change color or text of \"$name\"" -X PATCH "repos/$repo/labels/$(jq -rn --arg name "$name" '$name | @uri')" \
      -f color="$color" -f description="$description"
  fi
done < <(labels)
# GitHub gives these to every new repository. Ours take their place. One that is in use stays, also in discussions.
for name in bug documentation duplicate enhancement invalid question wontfix; do
  jq -e --arg name "$name" 'any(.[]; .name == $name)' <<< "$current" > /dev/null || continue
  issues="$(gh api "repos/$repo/issues?labels=$name&state=all&per_page=1" --jq length)"
  # shellcheck disable=SC2016 # a variable of GraphQL
  discussions="$(gh api graphql -f query='query($text: String!) { search(type: DISCUSSION, query: $text) { discussionCount } }' \
    -f text="repo:$repo label:\"$name\"" --jq .data.search.discussionCount)"
  if [[ "$issues" == 0 && "$discussions" == 0 ]]; then
    change "remove the unused \"$name\"" -X DELETE "repos/$repo/labels/$name"
  fi
done

echo "Settings"
current="$(now "repos/$repo" '{}')"
setting() {
  if [[ "$(jq -r --arg name "$1" '.[$name] | tostring' <<< "$current")" != "$2" ]]; then
    change "$3 ($1: $2)" -X PATCH "repos/$repo" -F "$1=$2"
  fi
}
setting has_issues true "turn on issues"
setting has_discussions true "turn on discussions, for questions"
setting has_wiki true "turn on the wiki"
setting has_projects false "turn off projects"
setting delete_branch_on_merge true "delete branches after they are merged"
state="$(now "repos/$repo/private-vulnerability-reporting" '{}')"
if [[ "$(jq .enabled <<< "$state")" != true ]]; then
  change "turn on private reports of security problems" -X PUT "repos/$repo/private-vulnerability-reporting"
fi

echo "Actions"
state="$(now "repos/$repo/actions/permissions/workflow" '{}')"
if ! jq -e '.default_workflow_permissions == "read" and .can_approve_pull_request_reviews == false' <<< "$state" > /dev/null; then
  change "workflows may only read, unless they ask for more" -X PUT "repos/$repo/actions/permissions/workflow" \
    -f default_workflow_permissions=read -F can_approve_pull_request_reviews=false
fi
state="$(now "repos/$repo/actions/permissions" '{}')"
if ! jq -e '.sha_pinning_required == true' <<< "$state" > /dev/null; then
  change "actions of others only with their full hash" -X PUT "repos/$repo/actions/permissions" \
    -F enabled=true -f allowed_actions="$(jq -r '.allowed_actions // "all"' <<< "$state")" -F sha_pinning_required=true
fi

# Before the rules, so that the keys are safe even if something below fails.
echo "Environment for releases"
environment="repos/$repo/environments/release"
state="$(now "$environment" '{}')"
if ! jq -e '.deployment_branch_policy.custom_branch_policies == true
  and any(.protection_rules[]?; .type == "required_reviewers")' <<< "$state" > /dev/null; then
  me=0
  if [[ "$mode" != --offline ]]; then me="$(gh api user --jq .id)"; fi
  body="$(mktemp)"
  jq -n --argjson me "$me" '{ reviewers: [{ type: "User", id: $me }],
    deployment_branch_policy: { protected_branches: false, custom_branch_policies: true } }' > "$body"
  change "set up \"release\", for the keys that only a release may use, after you have allowed it" -X PUT "$environment" --input "$body"
  rm -f "$body"
fi
state="$(now "$environment/deployment-branch-policies" '{}')"
while read -r id name; do
  change "\"$name\" may no longer use it" -X DELETE "$environment/deployment-branch-policies/$id"
done < <(jq -r '.branch_policies[]? | select((.name == "*/v*" and .type == "tag") | not) | "\(.id) \(.name)"' <<< "$state")
if ! jq -e 'any(.branch_policies[]?; .name == "*/v*" and .type == "tag")' <<< "$state" > /dev/null; then
  change "only tags such as kern/v1.0.0 may use it" -X POST "$environment/deployment-branch-policies" -f name='*/v*' -f type=tag
fi

echo "Rules"
rulesets="$(now "repos/$repo/rulesets?includes_parents=false" '[]')"
for file in .github/repository/branches.json .github/repository/tags.json; do
  name="$(jq -r .name "$file")"
  id="$(jq -r --arg name "$name" '.[] | select(.name == $name) | .id' <<< "$rulesets")"
  if [[ -z "$id" ]]; then
    change "add \"$name\", see $file" -X POST "repos/$repo/rulesets" --input "$file"
    continue
  fi
  state="$(now "repos/$repo/rulesets/$id" '{}')"
  # GitHub adds values of its own to the rules, but nobody else may be added to those who can ignore them.
  if ! jq -e --slurpfile wanted "$file" '$wanted[0] as $w | contains($w) and .bypass_actors == $w.bypass_actors
    and .conditions == $w.conditions' <<< "$state" > /dev/null; then
    change "change \"$name\" to $file" -X PUT "repos/$repo/rulesets/$id" --input "$file"
  fi
done

echo
if [[ "$count" == 0 ]]; then
  echo "Everything is as it should be."
elif [[ "$mode" == --apply ]]; then
  echo "$count changes made."
else
  echo "$count changes. Nothing was changed yet, that takes --apply."
fi
