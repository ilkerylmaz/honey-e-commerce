# Kovan — Arı Ürünleri E-Ticaret

> "Kovan" geçici proje adıdır.

Bal, polen ve propolis satan bir e-ticaret sitesi. Gerçek bir mağaza kalitesinde yazılmış bir portföy projesi; ödeme yalnızca iyzico sandbox ortamında çalışır.

## Yığın

| Katman | Teknoloji |
|---|---|
| Frontend | React 19 + TypeScript (Vite), TanStack Query, Tailwind CSS + shadcn/ui |
| Backend | Java 25, Spring Boot 4.1 (Maven), Spring Modulith, Flyway |
| Veri | PostgreSQL (lokalde Docker, dev/prod'da Supabase), Supabase Storage |
| Ödeme | iyzico Sandbox, 3D Secure |

## Klasörler

```
backend/    Spring Boot API (modüler monolit)
frontend/   React SPA
e2e/        Playwright testleri
docs/       Plan, ADR'ler, spec'ler, sözlük
scripts/    Yardımcı scriptler (Claude Code hook'ları dahil)
```

## Lokal geliştirme

Gereksinimler: Java 25, Node.js (22.22.2+, 24.15+ veya 26+), Docker.

```bash
cp .env.example .env               # değerleri doldur
docker compose up -d               # postgres + mailpit
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
cd frontend && npm ci && npm run dev
```

Sağlık sayfası: http://localhost:5173/durum · Claude Code kuralları: [CLAUDE.md](CLAUDE.md)

## Dokümanlar

- [Proje planı](docs/PLAN.md)
- [Mimari kararlar (ADR)](docs/adr/)
- [Özellik spec'leri](docs/specs/)
