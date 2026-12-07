#!/usr/bin/env bash
# PostToolUse: formats the edited frontend source file with the project's Prettier.
f=$(jq -r '.tool_input.file_path // empty' | tr -d '\r')
f="${f//\\//}"
case "$f" in
  */frontend/src/*.ts | */frontend/src/*.tsx | */frontend/src/*.css | */frontend/src/*.json)
    cd "$CLAUDE_PROJECT_DIR/frontend" && npx --no-install prettier --write "$f" >/dev/null 2>&1 ;;
esac
exit 0
