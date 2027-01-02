#!/bin/sh
# One number more than main's: run it once on every branch that will be
# merged, and commit VERSION with the rest. The CI's `version` check refuses
# a pull request whose VERSION is not above main's — which is what makes
# "every merge into main raises the version" true rather than a habit.
#
#   scripts/bump-version.sh          1.4 on main  ->  1.5 here
#   scripts/bump-version.sh major    1.4 on main  ->  2.0 here
set -eu
cd "$(dirname "$0")/.."
git fetch --quiet origin main
on_main=$(git show origin/main:VERSION 2>/dev/null || echo "0.0")
major=${on_main%%.*}
minor=${on_main#*.}
if [ "${1:-}" = "major" ]; then
  next="$((major + 1)).0"
else
  next="$major.$((minor + 1))"
fi
echo "$next" > VERSION
echo "VERSION: $on_main on main -> $next"
