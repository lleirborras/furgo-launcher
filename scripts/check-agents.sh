#!/usr/bin/env bash
# Validates .claude/agents/*.md frontmatter: name matches filename; description, tools, model present;
# model is one of haiku|sonnet|opus|fable. Exits non-zero on any problem.
set -u
cd "$(dirname "$0")/.." || exit 2
fail=0
shopt -s nullglob
files=(.claude/agents/*.md)
if [ ${#files[@]} -eq 0 ]; then echo "no agent files found"; exit 0; fi
for f in "${files[@]}"; do
  base=$(basename "$f" .md)
  fm=$(awk 'NR==1 && $0!="---"{exit} NR==1{next} $0=="---"{exit} {print}' "$f")
  name=$(printf '%s\n' "$fm" | sed -n 's/^name:[[:space:]]*//p' | head -1)
  model=$(printf '%s\n' "$fm" | sed -n 's/^model:[[:space:]]*//p' | head -1)
  desc=$(printf '%s\n' "$fm" | sed -n 's/^description:[[:space:]]*//p' | head -1)
  tools=$(printf '%s\n' "$fm" | sed -n 's/^tools:[[:space:]]*//p' | head -1)
  [ "$name" = "$base" ] || { echo "$f: name '$name' does not match filename '$base'"; fail=1; }
  [ -n "$desc" ] || { echo "$f: missing description"; fail=1; }
  [ -n "$tools" ] || { echo "$f: missing tools"; fail=1; }
  case "$model" in
    haiku|sonnet|opus|fable) ;;
    *) echo "$f: invalid model '$model'"; fail=1 ;;
  esac
done
[ $fail -eq 0 ] && echo "agents ok (${#files[@]} files)"
exit $fail
