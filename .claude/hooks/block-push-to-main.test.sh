#!/usr/bin/env bash
# Self-check for block-push-to-main.sh: feeds hook input on stdin and asserts exit codes.
hook="$(dirname "$0")/block-push-to-main.sh"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
git init -q -b main "$tmp/main"
git -C "$tmp/main" -c commit.gpgsign=false commit -q --allow-empty -m init
git -C "$tmp/main" worktree add -q -b some-branch "$tmp/wt" || exit 1

fails=0
check() { # expected-exit cwd command
  out=$(python3 -c 'import json,sys; print(json.dumps({"cwd":sys.argv[1],"tool_input":{"command":sys.argv[2]}}))' "$2" "$3" |
    CLAUDE_PROJECT_DIR="$tmp/main" "$hook" 2>/dev/null)
  got=$?
  if [ "$got" = "$1" ]; then echo "ok   $1  [$2] $3"; else echo "FAIL want $1 got $got  [$2] $3"; fails=1; fi
}
check 0 "$tmp/wt" "git push -u origin some-branch"
check 0 "$tmp/wt" "git -c credential.helper=x push -u origin some-branch"
check 0 "$tmp/wt" "git status && ls"
check 0 "" "git -C $tmp/wt push origin some-branch"
check 2 "$tmp/wt" "git push origin main"
check 2 "$tmp/wt" "git push origin refs/heads/main"
check 2 "$tmp/wt" "git push origin HEAD:main"
check 2 "$tmp/wt" "git push origin +main"
check 2 "$tmp/wt" "git -c x=y push origin main"
check 2 "$tmp/main" "git push"
check 2 "$tmp/main" "git -c x=y push -u origin"
check 2 "$tmp/wt" "git -C $tmp/main push"
check 2 "$tmp/wt" "git -C ../main push"
check 2 "" "git push"
exit $fails
