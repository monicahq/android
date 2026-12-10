#!/usr/bin/env bash
# Refuse any git push that targets main, or any push made while main is checked out.
# Work always goes through a branch and a pull request.
input=$(cat)
field() { printf '%s' "$input" | python3 -c 'import json,sys; d=json.load(sys.stdin); print(d.get("tool_input",{}).get("command","") if sys.argv[1]=="command" else d.get(sys.argv[1]) or "")' "$1"; }
cmd=$(field command)
# The folder the command runs in: a worktree session's cwd, not the main checkout in CLAUDE_PROJECT_DIR.
cwd=$(field cwd)
cwd=${cwd:-${CLAUDE_PROJECT_DIR:-.}}

# Keep only the git push segments of a compound command (split on ; & | and newlines),
# allowing -c key=value and -C dir options between git and push.
pushes=$(printf '%s\n' "$cmd" | tr ';&|' '\n\n\n' | grep -E '(^|[[:space:]])git([[:space:]]+-[cC][[:space:]]+[^[:space:]]+)*[[:space:]]+push([[:space:]]|$)')
[ -z "$pushes" ] && exit 0

block() {
  echo "Blocked: never push to main. Create a dated branch (YYYY-MM-DD-name) and open a pull request." >&2
  exit 2
}

printf '%s\n' "$pushes" | grep -qE '([[:space:]:+])(refs/heads/)?main([[:space:]]|$)' && block

# Check the branch checked out where each push runs, following its -C options.
# shortcut: words are split without shell quoting and a preceding cd is not followed; fine for usual commands.
set -f
while IFS= read -r seg; do
  # shellcheck disable=SC2086
  set -- $seg
  while [ $# -gt 0 ] && [ "$1" != git ]; do shift; done
  shift
  dir=$cwd
  while [ $# -gt 1 ] && [ "$1" != push ]; do
    case $1 in
      -C) case $2 in /*) dir=$2 ;; *) dir=$dir/$2 ;; esac; shift 2 ;;
      *) shift 2 ;;
    esac
  done
  [ "$(git -C "$dir" branch --show-current 2>/dev/null)" = main ] && block
done <<<"$pushes"
exit 0
