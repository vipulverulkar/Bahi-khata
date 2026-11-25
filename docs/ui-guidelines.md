# UI guidelines

- Material 3, green/white commercial theme (`core/designsystem/Theme.kt`):
  primary `#166534`, secondary `#16A34A`, warning `#F59E0B`,
  error `#DC2626`, background `#F8FAFC`.
- Card corners 12–16dp, 8dp spacing grid, 48dp touch targets.
- Semibold financial amounts (`AmountText`); debit/credit colors + labels,
  never color alone.
- Light + dark themes; responsive scrolling layouts; no heavy animations.
- Every list screen has loading / empty / error states (`Components.kt`).
- Bottom navigation: Home, Accounts, Entries, Reports, Settings + FAB
  (record transaction). Ledger is a detail destination under Accounts.
- Bilingual EN/HI via resources only (`values/strings.xml`,
  `values-hi/strings.xml`); Devanagari-capable system fonts; live switch via
  `LocaleHelper` without losing navigation state.
- Destructive actions archive with confirmation; history is preserved.
