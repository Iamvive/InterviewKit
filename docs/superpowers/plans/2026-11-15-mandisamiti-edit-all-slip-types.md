# MandiSamiti Edit All Slip Types Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make every deal and cash transaction slip editable from its list while ensuring edits update the original record and all reactive totals.

**Architecture:** Add an explicit cash transaction update operation through the domain repository and SQLDelight query. Reuse `DealEntryScreen` for deal edits; add a shared prefilled cash edit dialog used by party ledger and daily register. Return from deal edit to the originating party ledger, and let repository streams refresh totals after edits.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform, SQLDelight, Kotlin Coroutines/Flow, kotlinx-datetime.

**Spec:** `docs/superpowers/specs/2026-11-15-mandisamiti-edit-all-slip-types-design.md`

## Global Constraints

- Preserve the cash transaction ID, party, shop, transaction type, deal link, voice note, and creation time during edit.
- Cash edits support amount, payment mode, transaction date, and remarks.
- Reject invalid or non-positive amounts with visible feedback; keep the editor open on persistence failure.
- Deal edits use existing deal form calculations and save behavior.
- Keep existing slip sharing available.
- Return to the list that launched the edit after a successful save.

## Review Focus

- Existing cash row fields must survive editing unchanged: assert identity, linkage, transaction type, voice note, and `createdAt` remain preserved in the repository update path.
- Cash edits must invalidate reactive reads: confirm party balance and daily register summaries update after a saved amount change.
- A failed cash update must not dismiss the editor and must show an error that can be retried.
- Deal edit cancellation and save must return to the party ledger without showing the new-deal receipt flow.
- Empty, malformed, zero, and negative amount input must not reach persistence.

---

## File Map

- `core-domain/src/commonMain/kotlin/com/appwork/mandisamiti/domain/repository/CashTransactionRepository.kt` — expose an explicit update operation.
- `core-database/src/commonMain/sqldelight/com/appwork/mandisamiti/database/AppDatabase.sq` — update an existing cash row by ID.
- `core-data/src/commonMain/kotlin/com/appwork/mandisamiti/data/repository/OfflineFirstCashTransactionRepository.kt` — implement update while preserving record identity and marking it dirty for sync.
- `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/ui/components/CashTransactionEditDialog.kt` — shared prefilled editor for amount, payment mode, date, and remarks.
- `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/ui/ledger/PartyLedgerViewModel.kt` and `PartyLedgerScreen.kt` — persist cash edits and expose edit actions for deal/cash slips.
- `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/ui/register/DailyRegisterViewModel.kt` and `DailyCashRegisterScreen.kt` — persist cash edits and expose edit actions for daily register slips.
- `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/App.kt` — carry an optional party-ledger return target for deal edit navigation; preserve receipt preview for new deals.
- `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/ui/deal/DealEntryViewModel.kt` — prefill saved settlement fields and preserve original deal metadata/hidden deductions on edit.
- `composeApp/src/jvmTest/kotlin/com/appwork/mandisamiti/ui/deal/DealEntryViewModelTest.kt` — prevent deal edits from replacing saved values with defaults.

## Task 1: Add explicit cash transaction update persistence

**Files:**
- Modify: `core-domain/src/commonMain/kotlin/com/appwork/mandisamiti/domain/repository/CashTransactionRepository.kt`
- Modify: `core-database/src/commonMain/sqldelight/com/appwork/mandisamiti/database/AppDatabase.sq`
- Modify: `core-data/src/commonMain/kotlin/com/appwork/mandisamiti/data/repository/OfflineFirstCashTransactionRepository.kt`

**Interfaces:**
- Produces: `suspend fun updateTransaction(transaction: CashTransaction)` on `CashTransactionRepository`.
- Consumes: Existing `CashTransaction` model; update all mutable slip fields from the supplied copy, using its `id` as the update key.

- [ ] **Step 1: Add an SQLDelight update statement** named `updateCashTransaction` that updates `amount_paisa`, `payment_mode`, `transaction_date`, `remarks`, `updated_at`, and `sync_status` for the matching existing `id`. Do not insert a row when the ID is missing.
- [ ] **Step 2: Add `updateTransaction(transaction: CashTransaction)` to the repository interface** and implement it in `OfflineFirstCashTransactionRepository` using the generated update query.
- [ ] **Step 3: Ensure update persistence marks the row dirty** (`sync_status = 0`) and does not change immutable fields or `created_at`.
- [ ] **Step 4: Inspect generated SQLDelight API/build compilation** with `./gradlew :core-data:compileKotlinJvm` and correct query argument mismatches.

## Task 2: Build a reusable cash slip editor

**Files:**
- Create: `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/ui/components/CashTransactionEditDialog.kt`

**Interfaces:**
- Consumes: `CashTransaction`, saving state, optional error, dismiss callback, and `onSave(updatedTransaction: CashTransaction)`.
- Produces: A prefilled dialog that edits amount, payment mode, transaction date, and remarks; preserves transaction identity and other non-editable fields.

- [ ] **Step 1: Define the dialog API** with `transaction`, `isSaving`, `error`, `onDismiss`, and `onSave` parameters.
- [ ] **Step 2: Prefill amount as rupees with up to two decimal places, payment mode from the existing enum, date as ISO `yyyy-MM-dd` in the current system time zone, and existing remarks.** Convert the parsed amount to integer paisa and the selected local date to epoch milliseconds at local start of day.
- [ ] **Step 3: Validate amount and date before invoking `onSave`.** Empty, malformed, zero, or negative amount and invalid date show inline feedback and do not invoke persistence.
- [ ] **Step 4: Construct the changed row with `copy`, preserving immutable fields, updating only the four editable values plus `updatedAt` and `syncStatus = 0`; disable duplicate submission while saving and keep errors visible.**
- [ ] **Step 5: Confirm the component uses only commonMain Compose and kotlinx-datetime APIs.**

## Task 3: Add edit actions and persistence to ledger/register cash slips

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/ui/ledger/PartyLedgerViewModel.kt`
- Modify: `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/ui/ledger/PartyLedgerScreen.kt`
- Modify: `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/ui/register/DailyRegisterViewModel.kt`
- Modify: `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/ui/register/DailyCashRegisterScreen.kt`

**Interfaces:**
- Consumes: Task 1 repository operation and Task 2 dialog.
- Produces: `updateCashTransaction(transaction: CashTransaction)` handlers in both view models; an Edit action for each cash row in both list screens.

- [ ] **Step 1: Add saving/error state and `updateCashTransaction(transaction)` to `PartyLedgerViewModel`.** Call `cashRepository.updateTransaction`, set/clear saving state, and retain a visible error on failure.
- [ ] **Step 2: Add equivalent update state and handler to `DailyRegisterViewModel`.** Keep the register flow reactive so totals and row values are recomputed after persistence.
- [ ] **Step 3: Add Edit action to `FintechCashCard` and show the shared dialog from `PartyLedgerScreen`.** Keep all other card actions intact.
- [ ] **Step 4: Add Edit action to each transaction card in `DailyCashRegisterScreen` and show the same dialog.** Include every transaction type already present in the list, not only cash-in/out rows.
- [ ] **Step 5: Check that successful updates close the dialog, while validation and repository errors leave it open with feedback.**

## Task 4: Expose deal editing from slips and preserve origin navigation

**Files:**
- Modify: `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/ui/ledger/PartyLedgerScreen.kt`
- Modify: `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/App.kt`
- Modify: `composeApp/src/commonMain/kotlin/com/appwork/mandisamiti/ui/deal/DealEntryViewModel.kt`
- Modify: `composeApp/src/jvmTest/kotlin/com/appwork/mandisamiti/ui/deal/DealEntryViewModelTest.kt`

**Interfaces:**
- Consumes: Existing `DealEntry(existingDealId)` edit path.
- Produces: An Edit action on every ledger deal slip; successful or cancelled deal edit returns to the originating party ledger.

- [ ] **Step 1: Add `onEditDeal` to `PartyLedgerScreen` and `FintechDealCard`; display an Edit action alongside the existing share action.**
- [ ] **Step 2: Extend `Screen.DealEntry` with an optional `returnToPartyId`** and open it from the selected ledger deal with that party ID.
- [ ] **Step 3: Route Back from a deal edit to `Screen.PartyLedger(returnToPartyId)`; route Back from a new deal to Home as today.**
- [ ] **Step 4: On save of an existing deal, return to the origin ledger and do not open receipt preview.** Keep new deal saves on the current receipt-preview flow.
- [ ] **Step 5: Preserve loaded deal deductions, commodity ID, dates, creation time, receipt photo, voice note, and remarks when saving an edit; add a regression test using non-default charges.**
- [ ] **Step 6: Verify the party ledger refreshes from its existing repository streams and that the share-slip action remains available.**

## Task 5: Final integration review

**Files:**
- Review all files listed above.

- [ ] **Step 1: Inspect the full diff** against the approved spec for immutable cash fields, all list surfaces, error handling, and origin-aware navigation.
- [ ] **Step 2: Build the affected multiplatform modules** with `./gradlew :composeApp:compileKotlinMetadata :composeApp:compileKotlinJvm` and resolve compilation failures.
- [ ] **Step 3: Manually walk the acceptance flows:** edit a ledger deal, edit a ledger cash row, edit a daily-register cash row, cancel each editor, trigger invalid amount/date feedback, and confirm totals refresh after save.
- [ ] **Step 4: Confirm existing share-slip behavior and new-deal receipt preview remain intact.**
