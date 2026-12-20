# Kovan: a web shop for bee products

[Türkçe](README.tr.md)

A complete online shop for honey, pollen and propolis: catalog, cart, checkout with 3D Secure card payment, orders, refunds and an admin panel. Built as a portfolio project with the care a real shop needs.

> **No real money.** Payments run against a simulated bank or the iyzico *sandbox*. The backend refuses to start with any other payment address. The shop, its products and its customers are made up.

<p align="center">
  <img src="docs/images/home.jpg" width="72%" alt="Home page of the shop">
  <img src="docs/images/home-phone.jpg" width="25%" alt="Home page on a phone">
</p>

The user interface is Turkish, code and commit messages are English, and the documents in `docs/` are Turkish.

## What it does

- **Shop:** categories, filters, typo-tolerant search, product variants, favorites, a guest cart that joins the account at login
- **Account:** registration with e-mail verification, password reset, addresses, order history
- **Checkout:** stock reservation, 3D Secure card payment, retry after a declined card, order e-mails
- **Admin:** products and stock, images, order fulfilment, cancellations and refunds, members, a sales dashboard, an audit log

## Screens

| | |
|---|---|
| ![Honey category with its filters](docs/images/category.jpg)<br>Category with filters | ![Product page of a chestnut honey](docs/images/product.jpg)<br>Product |
| ![Cart drawer with the way to free shipping](docs/images/cart.jpg)<br>Cart | ![A shipped order in the customer account](docs/images/order.jpg)<br>Order history |
| ![Admin dashboard with sales figures and a chart](docs/images/admin-dashboard.jpg)<br>Admin: dashboard | ![An order in the admin panel](docs/images/admin-order.jpg)<br>Admin: order |

These are the sample data of a local run; `cd e2e && npm run screenshots` takes them again. The product pictures are computer generated.

## Worth a look

- **Stock is reserved when the order is placed, not when it is paid.** Ten customers racing for the last jar end with one order. An unpaid order gives its stock back after 15 minutes. ([ADR-0005](docs/adr/0005-stok-rezervasyonu.md))
- **An unclear payment result is never guessed.** If the provider does not answer, the card is not charged again; a background job asks how it ended. A partial unique index is the last defence against charging twice. ([ADR-0004](docs/adr/0004-iyzico-3ds-direct-api.md))
- **The bank's HTML never runs in the shop.** Only the form fields are read from it and sent with the shop's own form, under a strict Content Security Policy. ([F6 §6](docs/specs/F6-hardening.md))
- **An order is cancelled only when its money is surely on its way back.** Refunds survive timeouts and partial success. ([F5 §5.3](docs/specs/F5-admin.md))
- **Module boundaries are tests.** The backend is a modular monolith; Spring Modulith and ArchUnit fail the build when a module reaches into another one. ([ADR-0001](docs/adr/0001-moduler-monolit.md))
- **The API contract cannot drift.** The frontend's client is generated from the backend's OpenAPI document, and CI fails if the committed one is out of date. ([ADR-0008](docs/adr/0008-openapi-client-uretimi.md))

Start with the [architecture document](docs/architecture.md) for the module map, the payment flow and the data model.

## Stack

| | |
|---|---|
| Frontend | React 19, TypeScript, Vite, TanStack Query, Tailwind CSS |
| Backend | Java 25, Spring Boot 4.1, Spring Modulith, Spring Security, JPA, Flyway |
| Data | PostgreSQL 17 (Docker locally, Supabase when deployed) |
| Payment | iyzico sandbox with 3D Secure, or a built-in simulation |
| Tests | JUnit, Testcontainers, ArchUnit, WireMock, Vitest, Testing Library, Playwright, axe |

## Run it

You need Java 25, Node.js (22.22.2+, 24.15+ or 26+) and Docker. No account or key is needed: payments are simulated and e-mails are caught locally.

```bash
docker compose up -d                                   # Postgres and Mailpit
cd backend && APP_SEED_ORDERS=true ./mvnw spring-boot:run
```

In a second terminal:

```bash
cd frontend && npm ci && npm run dev
```

In PowerShell, start the backend with `$env:APP_SEED_ORDERS='true'; .\mvnw spring-boot:run`.

| | |
|---|---|
| Shop | http://localhost:5173 |
| Admin panel | http://localhost:5173/admin |
| E-mails the shop has sent | http://localhost:8025 |
| API documentation | http://localhost:8080/swagger-ui.html |

### Sample accounts

`APP_SEED_ORDERS=true` adds these accounts, some other customers and a month of orders, once. It works only in the `local` profile; without it there are products but no accounts.

| | E-mail | Password |
|---|---|---|
| Customer | `deniz@kovan.example` | `kovan-ornek-musteri` |
| Admin | `yonetici@kovan.example` | `kovan-ornek-yonetici` |

### Test cards

Any name, any future date, any CVC. The code on the simulated bank page is `283126`.

| Card | Result |
|---|---|
| `5528 7900 0000 0008` | Paid |
| `4111 1111 1111 1129` | Declined: insufficient funds |

To pay through the iyzico sandbox instead, copy `.env.example` to `.env`, fill in your sandbox keys and set `APP_PAYMENT_PROVIDER=iyzico`.

## Tests

```bash
(cd backend && ./mvnw verify)                          # needs Docker
(cd frontend && npm run lint && npm run typecheck && npm test)
```

The end-to-end tests drive a real browser against a production build. They use their own database and ports (8090, 5190) and never read `.env`.

```bash
(cd backend && ./mvnw package -DskipTests)
(cd frontend && npm ci)
cd e2e && npm ci && npm run browser:install
npm test
```

All of this runs on every pull request.

## Folders

```
backend/    Spring Boot API
frontend/   React single-page application
e2e/        Playwright tests
docs/       Architecture, decisions (adr/), feature specs (specs/), plan
```

Built with [Claude Code](https://claude.com/claude-code), one spec at a time; its rules for this repository are in [CLAUDE.md](CLAUDE.md).
