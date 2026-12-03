# Accounting rules (source of truth: `AccountingEngine`)

Balance convention: **positive = counterparty owes the business
(receivable); negative = business owes the counterparty (payable)**.
The UI always pairs the number with a direction label
(`you_will_receive` / `you_need_to_pay`).

| Relationship | RECEIVED effect | PAID effect |
|---|---|---|
| CUSTOMER_RECEIVABLE | balance − amount | balance + amount |
| PERSONAL_LENT | balance − amount | balance + amount |
| SUPPLIER_PAYABLE | balance − amount (refund/return settles) | balance − amount |
| PERSONAL_BORROWED | balance − amount | balance − amount (repayment) |

Note: the blueprint §6 formula line for suppliers reads
`Opening + Received − Paid`, but its worked examples (§6) and the
acceptance table (§15) both require refund-received to *reduce* the
payable (10,000 − 4,000 paid − 500 refund = 5,500). The implemented rule
above satisfies every acceptance case; true reversals use inverse-type
contra entries.

- Money in integer minor units (paise); never Float/Double.
- Ordering: `transactionDate`, then `createdAt`, then stable `id`.
- Reversed rows are skipped in balances but kept for history; a `REVERSAL`
  compensating row is written instead of editing history.
- Debit/credit (business books): RECEIVED → credit, PAID → debit,
  OPENING/ADJUSTMENT → debit for receivables, credit for payables,
  REVERSAL → the mirror side.
- Blueprint §15 acceptance cases are unit-tested in `AccountingEngineTest`:
  customer 5000 − 2000 + 500 = 3500; supplier 10000 − 4000 + 500 = 5500;
  personal lent/borrowed 5000 − 2000 = 3000.
- Bills: pakka (`INVOICE`) and kacha (`KACHA_BILL`) both post an ADJUSTMENT
  charge for the grand total and move stock; cancelling reverses both.
  Kacha forces GST 0 (no CGST/SGST/IGST, no inter-state, no place of
  supply), keeps its own `KACHA/yy-yy/NNNN` sequence, counts as sales in
  profit & loss, and is excluded from the GST summary. Credit notes apply
  to either kind, capped at what is left on the bill.
