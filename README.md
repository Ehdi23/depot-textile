<img src="assets/icon.svg" width="64" height="64" alt="">

# depot-textile

Point-of-sale and stock management software for retail stores, built first for clothing shops in
Algeria.

A cashier scans an article, takes the payment and prints the receipt; the stock of the shop is
updated at once; every evening the register is closed with a reliable cash report. Later phases
add retail management functions (receptions, inventory counts, reports) and online orders
confirmed with the customer on WhatsApp.

## Where it runs

The software is installed in the shop, on one of its computers, and the registers of the shop use
it over the shop network. Sales therefore continue when the internet connection is down.

The starting point is one store with two registers; the software handles several stores. The
interface is in French, with Arabic possible later, and amounts are in Algerian dinar (DA).

## Users and roles

| Role          | Can do                                                                                 |
|---------------|----------------------------------------------------------------------------------------|
| Cashier       | Sell, take payments, print receipts, open and close their own register                 |
| Manager       | Everything a cashier does, plus: manage products and stock, cancel or refund a sale, read reports |
| Administrator | Everything, plus: create users, change store settings, back up and restore data        |

## What it does

**Sale at the register.** Scan of a barcode or a QR code (scanning twice raises the quantity),
manual search by name, reference or code, cart with discounts on a line or on the total, payment
in cash, by card or both, receipt printed and reprintable, sales put on hold, returns and
cancellations reserved to the manager with a reason, list of the sales of the day.

**Products and stock.** Product sheet with purchase price, sale price, alert threshold and photo;
variants by size, colour and other attributes, each with its own stock; stock per store with a
computed total, never negative; receptions, inventory counts, alerts under the threshold, import
from Excel or CSV; a history of every stock movement with date and user; a printable QR shelf
label for each article.

**Cash control.** Opening float, cash in and out with a reason, closing with expected cash,
counted cash and the difference, a printable closing report, and a closed day that only an
administrator can modify, with a trace.

**Online orders.** A public order page shows products and their availability; the order arrives
in the software, is confirmed with the customer on WhatsApp, and the stock is reduced exactly
once at confirmation.

**Reports, data and security.** Sales by day, week and month, best and worst sellers, stock value
and margin, exports to Excel, CSV and PDF; daily automatic backup with simple restore; protected
passwords; a journal of sensitive actions.

## Delivery phases

| Phase | Content | Expected result |
|-------|---------|-----------------|
| 1. Basic register | Products with variants, stock per store, printable QR code, scan, sale, payment, printed receipt, stock updated at each sale | A shop can sell every day |
| 2. Cash control | Users and roles, opening float, cash in and out, closing, returns, discounts | The register is checked every evening |
| 3. Full management | Receptions, inventory counts, alerts, reports, Excel import, backups, online orders with WhatsApp confirmation | Retail management functions covered |

Each phase is tested in a shop before the next one starts. Phase 1 is in development.
