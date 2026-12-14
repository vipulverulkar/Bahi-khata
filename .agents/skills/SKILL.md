---
name: kotlin-android
description: Modern Kotlin, Jetpack Compose, and offline-first multi-tenant Android architecture standards. Use whenever writing, refactoring, or debugging Kotlin code, Room entities, ViewModels, or Compose UI.
---

# Kotlin & Android Development Skill

## 1. Core Kotlin Standards
- **Language Version:** Kotlin 2.0+ with strict null-safety. Never use `!!` (double-bang); prefer `?.let`, `?:`, or `requireNotNull()`.
- **Concurrency:** Use Kotlin Coroutines and `Flow`. Never use `GlobalScope`. Always inject `CoroutineDispatcher`s (e.g., `Dispatchers.IO` for disk/network) rather than hardcoding them.
- **Immutability:** Prefer `val` over `var`. Use `kotlinx.collections.immutable` (`ImmutableList`) or standard read-only `List` for UI state models to ensure Compose stability.
- **Domain Modeling:** Use `sealed interface` for UI states (`Loading`, `Success`, `Error`) and domain events, and `data class` for entities and state holders.

## 2. Offline-First & Multi-Tenant Data Layer (Room)
- **Single Source of Truth:** UI always observes Room `Flow`s. Network calls write to Room; they never bypass Room to update UI directly.
- **Tenant Isolation:** Every tenant-scoped `@Entity` and `@Query` MUST filter by `instituteId: String`. Never query across tenants.
- **Sync & Soft-Delete Metadata:** Every synced entity must include:
  - `syncStatus: SyncStatus` (`SYNCED`, `PENDING_CREATE`, `PENDING_UPDATE`, `PENDING_DELETE`)
  - `updatedAt: Long` (epoch millis)
  - `isDeleted: Boolean` (soft delete flag; queries must filter `WHERE isDeleted = 0`)
- **Background Sync:** Use `WorkManager` with `NetworkType.CONNECTED` constraints and exponential backoff for pushing pending Room records.
- **Local Media:** Copy picked images into `context.filesDir` (compressed via `Bitmap.compress`), save the relative local path in Room, and queue upload via `WorkManager`.

## 3. UI Layer (Jetpack Compose & Material 3)
- **Architecture:** Strict Unidirectional Data Flow (UDF). `ViewModel` exposes `StateFlow<UiState>` using `.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initialState)`.
- **Stateless Composables:** Screen composables collect state and pass plain data + event lambdas down to stateless child composables.
- **Dynamic White-Label Theming:** Read primary/secondary brand colors and domain labels (e.g., "Course" vs "Batch") from the active `Institute` configuration rather than hardcoding hex colors or domain nouns.
- **Lists & Performance:** Always provide stable `key` lambdas in `LazyColumn` and `LazyRow` (`items(list, key = { it.id })`).

## 4. Dependency Injection & Build
- **DI:** Use Hilt (`@HiltViewModel`, `@Inject`, `@Module`).
- **Serialization:** Use `kotlinx.serialization` for local `.json` backup/restore and network DTOs.
- **Verification:** Before finishing any task, ensure all new code compiles cleanly with `./gradlew compileDebugKotlin` and passes unit tests with `./gradlew testDebugUnitTest`.

---
name: android-testing
description: Unit testing, Room database migration testing, Compose UI testing, and Gradle build verification standards for Kotlin Android projects.
---

# Android Testing & Gradle Verification Skill

## 1. Unit Testing (Coroutines, Flow, ViewModels)
- **Frameworks:** Use `JUnit4` (or `JUnit5`), `MockK` for mocking repositories, and `Turbine` (`flow.test { ... }`) for testing Kotlin `Flow` and `StateFlow` emissions.
- **Coroutine Rules:** Always replace `Dispatchers.Main` with `StandardTestDispatcher` or `UnconfinedTestDispatcher` using a custom `MainDispatcherRule` and `runTest { ... }`.
- **Tenant Isolation Tests:** Every new DAO test must explicitly verify that querying for `instituteId = "A"` never returns records belonging to `instituteId = "B"`, and never returns records where `isDeleted = 1`.

## 2. Room Database & Migration Testing
- **Schema Export:** Keep `exportSchema = true` in `@Database` and commit generated JSON schemas under `app/schemas/`.
- **In-Memory DB:** Use `Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()` for fast DAO tests.
- **Migrations:** Whenever incrementing the database version, write an explicit `Migration(oldVersion, newVersion)` and verify it using `MigrationTestHelper`.

## 3. Jetpack Compose UI Testing
- **Selectors:** Tag interactive or dynamic elements with `Modifier.testTag("...")` for reliable queries (`onNodeWithTag`) instead of fragile text matching (since white-label domain labels change per institute).
- **State Verification:** Test stateless screen composables directly by passing mock `UiState` objects and verifying callback lambdas fire on click/input.

## 4. Mandatory Build & Test Commands
Run these commands via terminal before marking any coding task complete:
1. `./gradlew testDebugUnitTest` (Run all ViewModel, UseCase, and Mapper unit tests)
2. `./gradlew assembleDebug` (Verify Hilt DI graph, Room KSP codegen, and resources compile)

## 5. Firebase Firestore Sync Engine
- **Firestore Path Structure:** Scope all cloud documents under `institutes/{instituteId}/{collection}/{documentId}` to enforce multi-tenant isolation at the database rule level.
- **Push Sync (`WorkManager`):**
  - Query Room for all records where `syncStatus != SyncStatus.SYNCED`.
  - Use Firestore `WriteBatch` (max 500 ops per batch) to push `PENDING_CREATE` and `PENDING_UPDATE` records, and perform soft-delete updates (`isDeleted = true`) for `PENDING_DELETE`.
  - On batch success, update local Room `syncStatus = SyncStatus.SYNCED`.
- **Pull Sync & Conflict Resolution:**
  - Query Firestore for documents where `updatedAt > lastLocalSyncTimestamp`.
  - Apply **Last-Write-Wins (LWW)** based on `updatedAt` epoch milliseconds: only overwrite a local Room record if the incoming Firestore `updatedAt` is newer AND the local record is not currently `PENDING_UPDATE` or `PENDING_DELETE`.
- **Media Upload Pipeline:**
  - Upload local compressed images (`context.filesDir/...`) to Firebase Storage at `institutes/{instituteId}/media/{fileName}` first.
  - Once `downloadUrl` is retrieved, save it to the Room entity, mark `syncStatus = PENDING_UPDATE`, and trigger metadata sync.
