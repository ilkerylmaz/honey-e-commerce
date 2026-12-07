#!/usr/bin/env bash
# PreToolUse: blocks edits to the generated API client and to migrations that are already on main.
# Paths arrive with backslashes on Windows, and jq may print CRLF.
set -euo pipefail
f=$(jq -r '.tool_input.file_path // empty' | tr -d '\r')
[ -z "$f" ] && exit 0
f="/${f//\\//}"
root="${CLAUDE_PROJECT_DIR:-.}"

case "$f" in
  */frontend/src/shared/api/generated/*)
    echo "Üretilmiş API client'ı elle düzenlenmez. Backend DTO'sunu değiştirip 'npm run api:generate' çalıştır." >&2
    exit 2 ;;
  */backend/src/main/resources/db/migration/V*.sql)
    rel="backend/src/main/resources/db/migration/${f##*/db/migration/}"
    for ref in main origin/main; do
      if git -C "$root" cat-file -e "$ref:$rel" 2>/dev/null; then
        echo "Bu migration main'e girmiş, değiştirilemez. Yeni bir V{n}__aciklama.sql oluştur." >&2
        exit 2
      fi
    done ;;
esac
exit 0
