# Architecture

Clean Architecture + MVVM, single Gradle module with feature packages
(blueprint §3; extract modules only when build times justify it).

```
Presentation  Compose screens + components (feature/*)
              ViewModels (immutable UI state, UI events)
              Navigation Compose (Routes, BahiKhataNavGraph)
Domain        models, repository interfaces, use cases,
              AccountingEngine (all financial rules live here)
Data          Room entities + DAOs, repository impls, mappers,
              DataStore (PreferencesManager), backup sources
DI            Hilt (AppModule @Singleton bindings)
```

Rules enforced in code:

1. Composables never reference DAOs (only ViewModels + use cases).
2. ViewModels contain no arithmetic — they call `AccountingEngine`/use cases.
3. `TransactionRepositoryImpl` is the only writer of financial rows and wraps
   insert + audit in `db.withTransaction`.
4. Room is the source of truth; UI observes `Flow` from DAOs.
5. `businessId` is checked on every financial write — cross-business writes
   throw `IllegalArgumentException`.
6. Money travels as `Money(paise)` end to end; parsing happens once at the
   UI boundary (`Money.parseInput`).
