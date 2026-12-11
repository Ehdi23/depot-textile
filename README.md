<img src="assets/icon.svg" width="64" height="64" alt="">

# depot-textile

Backend of a point-of-sale (POS) and stock management software for retail stores, built first for
clothing shops in Algeria.

A cashier scans an article, takes the payment and prints the receipt; the stock of the shop is
updated at once; every evening the register is closed with a reliable cash report. Later phases
add retail ERP functions (receptions, inventory counts, reports) and online orders confirmed with
the customer on WhatsApp.

This repository holds the REST API only. The desktop screens used at the register are a separate
client.

## Status

Bootstrap. The project skeleton, the security base, the quality gates and the CI are in place.
No business feature is implemented yet.

## How it runs

The API is installed **in the shop**, on one of its computers, with its database on the local
disk. The registers of the shop talk to it over the local network, so sales continue without
internet.

| Constraint                                   | Consequence in this project                         |
|----------------------------------------------|-----------------------------------------------------|
| The register must work offline               | API and database run on a shop computer             |
| Shop computers run Windows 8                 | Java 17 and an embedded H2 database; no Docker      |
| Users sign in with a password or a PIN       | Accounts are managed by the API, which signs its own tokens |
| Interface in French, Arabic possible later   | Messages are resolved from keys, never hard-coded   |
| Currency: Algerian dinar (DA)                | Amounts in `BigDecimal`; formatting is done by the client |
| Adding an article by scan takes under a second | Indexed lookups by barcode, QR identifier and reference |

Starting point: 1 store and 2 registers. The software handles several stores.

## Users and roles

| Role (code)               | Can do                                                                 |
|---------------------------|------------------------------------------------------------------------|
| Cashier (`CASHIER`)       | Sell, take payments, print receipts, open and close their own register |
| Manager (`MANAGER`)       | Everything a cashier does, plus: manage products and stock, cancel or refund a sale, read reports |
| Administrator (`ADMIN`)   | Everything, plus: create users, change store settings, back up and restore data |

## Scope

**Sale at the register.** Scan (barcode or QR code; scanning twice raises the quantity), manual
search by name, reference or code, cart with discounts on a line or on the total, payment in
cash, by card or mixed, receipt printed and reprintable, held sales, returns and cancellations
reserved to the manager with a reason, list of the sales of the day.

**Products and stock.** Product sheet with purchase price, sale price, alert threshold and photo;
variants by size, colour and other attributes, each with its own identifier and stock; stock per
store with a computed total; receptions, inventory counts, alerts under the threshold, import
from Excel or CSV; a history of every stock movement with date and user; a printable QR shelf
label for each article.

**Cash control.** Opening float, cash in and out with a reason, closing with expected cash,
counted cash and the difference, a printable closing report, and a closed day that only an
administrator can modify, with a trace.

**Online orders.** A public order page shows products and their availability; the order arrives
in the software, is confirmed with the customer on WhatsApp, and the stock is reduced exactly
once at confirmation.

**Reports, data and security.** Sales by day, week and month, best and worst sellers, stock value
and margin, exports to Excel/CSV and PDF; daily automatic backup with simple restore; hashed
passwords; a journal of sensitive actions.

## Delivery phases

| Phase | Content | Expected result |
|-------|---------|-----------------|
| 1. Basic register | Products with variants, stock per store, printable QR code, scan, sale, cash payment, printed receipt, stock updated at each sale | A shop can sell every day |
| 2. Cash control | Users and roles, opening float, cash in and out, closing, returns, discounts | The register is checked every evening |
| 3. Full management | Receptions, inventory counts, alerts, reports, Excel import, backups, online orders with WhatsApp confirmation | Retail ERP functions covered |

Each phase is tested in a shop before the next one starts.

## Getting started

Requirements: a JDK 17 or newer (the build targets Java 17). Docker is needed only for one
integration test.

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local   # start the API on http://localhost:8080
./mvnw test                                               # unit tests
./mvnw verify                                             # everything the CI checks
```

With the `local` profile the database is in memory and is lost when the application stops.
The API documentation is served at `/swagger-ui.html`.

To run it as in a shop:

```bash
./mvnw package
DB_PASSWORD=choose-one DEPOT_TEXTILE_DATA_DIR=./data \
  java -jar target/depot-textile-0.0.1-SNAPSHOT.jar --spring.profiles.active=store
```

The data directory then holds the database and the token signing key. It is the only thing to
back up.

## Technical decisions

| Decision | Reason |
|----------|--------|
| Java 17, Spring Boot 4 | Java 17 is the newest long-term version that was supported on Windows 8; Spring Boot 4 accepts it |
| H2 in file mode in the shops | Runs inside the application: nothing else to install or administer on a Windows 8 computer |
| Schema kept compatible with PostgreSQL | Leaves a way out if the shops move to newer computers or to a central server; checked by a test |
| Accounts and tokens managed by the API | An external identity provider cannot be reached offline |
| Signing key generated at first start | No secret to type at installation, none in the repository |
| Modular monolith (Spring Modulith) | One application to install per shop, with module boundaries checked by a test |

## Risks to settle before phase 1

- **Java 17 on Windows 8 is no longer tested by its vendors**, because Windows 8 itself is out of
  support. The application must be started on a real shop computer before development goes far.
  If it fails, the alternative is to upgrade the shop computers.
- **H2 holds the sales of a shop.** It is reliable for one application on one computer, but less
  proven than PostgreSQL after a power cut. Backups (planned in phase 3) should be
  brought forward to phase 1.
- **The desktop client is not started.** Its technology must also run on Windows 8, and it drives
  the receipt printer, the scanner and the cash drawer.
- **The shop network is not encrypted.** Registers reach the API over the local network in plain
  HTTP unless a certificate is set up at installation.

## Open questions

- Must VAT and a legal invoice number be handled?
- Must customer records and sales on credit be handled?
- Which receipt printer, barcode scanner and cash drawer models?
- Variant attributes beyond size and colour (material, shoe size, other)?
- Suppliers and purchase orders: first version or later?
- Stock transfer between stores: first version or later?
- At the register, is a sale with no stock blocked, or allowed with a warning?
- QR codes: one per variant, or one per article with the variant chosen on screen? Scanned with a
  wireless reader, a tablet or a phone on the shop Wi-Fi?
- Online orders: is there already a site or an order page? From which store is the stock taken at
  confirmation? Does the "Available" status describe the order or the product?
- WhatsApp: prepared message with manual confirmation, or the WhatsApp Business API?
- Delivery: fees per wilaya, carrier, cash on delivery?
- Budget and deadline for each phase?

## Project conventions

Architecture, coding rules, business invariants and CI rules are in [CLAUDE.md](CLAUDE.md).
