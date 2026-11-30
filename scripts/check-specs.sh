#!/usr/bin/env bash
# Checks feature specs in docs/specs/*.md that define requirements:
#  - every "- REQ-AREA-NNN" line has an "Acceptance:" line within the next 3 lines
#  - requirement IDs are unique across all spec files
# Files without requirement lines are ignored. Exits non-zero on any problem.
set -u
cd "$(dirname "$0")/.." || exit 2
fail=0
shopt -s nullglob
files=(docs/specs/*.md)
ids=$(mktemp)
trap 'rm -f "$ids"' EXIT
for f in "${files[@]}"; do
  awk -v file="$f" '
    /^- REQ-[A-Z]+-[0-9]+/ {
      if (pending != "") { print file ": " pending " has no Acceptance line"; bad = 1 }
      match($0, /REQ-[A-Z]+-[0-9]+/)
      id = substr($0, RSTART, RLENGTH)
      print id "\t" file >> ids_out
      pending = id; line = NR; next
    }
    pending != "" {
      if ($0 ~ /Acceptance:/) { pending = "" }
      else if (NR - line >= 3) { print file ": " pending " has no Acceptance line within 3 lines"; bad = 1; pending = "" }
    }
    END { if (pending != "") { print file ": " pending " has no Acceptance line"; bad = 1 } exit bad }
  ' ids_out="$ids" "$f" || fail=1
done
dups=$(cut -f1 "$ids" | sort | uniq -d)
if [ -n "$dups" ]; then
  echo "duplicate requirement IDs:"; echo "$dups"; fail=1
fi
[ $fail -eq 0 ] && echo "specs ok ($(wc -l < "$ids" | tr -d ' ') requirements)"
exit $fail
