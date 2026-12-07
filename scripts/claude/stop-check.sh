#!/usr/bin/env bash
# Stop: quick compile/typecheck of whatever has uncommitted changes. All tests run in CI.
# Do not block twice in a row, otherwise an unfixable error loops forever.
[ "$(jq -r '.stop_hook_active // false' | tr -d '\r')" = "true" ] && exit 0
cd "$CLAUDE_PROJECT_DIR" || exit 0
changed=$(git status --porcelain)

if echo "$changed" | grep -q ' frontend/' && [ -d frontend/node_modules ]; then
  if ! out=$(cd frontend && npm run -s typecheck 2>&1); then
    echo "Frontend typecheck başarısız:" >&2
    echo "$out" | tail -40 >&2
    exit 2
  fi
fi
if echo "$changed" | grep -q ' backend/'; then
  if ! out=$(cd backend && ./mvnw -q test-compile 2>&1); then
    echo "Backend derlenmiyor:" >&2
    echo "$out" | tail -40 >&2
    exit 2
  fi
fi
exit 0
