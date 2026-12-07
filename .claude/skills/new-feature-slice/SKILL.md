---
name: new-feature-slice
description: Checklist for developing one feature slice from spec to pull request (docs/PLAN.md §16.2).
disable-model-invocation: true
---
1. **Spec:** kullanıcıyla mülakat → `docs/specs/F{n}-{ad}.md` (amaç, kapsam dışı, uçlar, Given/When/Then, kenar durumları, test listesi).
2. **Plan:** plan mode; dosyalar, migration, iş paketleri, bağımlılıklar. Onay al.
3. **Sözleşme:** DTO ve controller imzaları → `regen-api` → commit.
4. **Uygulama:** backend-dev / frontend-dev; dosya sahipliği klasör bazında.
5. **Doğrulama:** test-engineer, ardından spec-reviewer; auth/ödeme/güvenlik dokunuyorsa security-reviewer.
6. **PR:** şablonu doldur, CI yeşil, diff'i kullanıcı okur ve merge eder.
