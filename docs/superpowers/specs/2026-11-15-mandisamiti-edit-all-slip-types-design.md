# MandiSamiti Edit Actions for All Slip Types

## Goal

Let users correct any deal slip or cash transaction slip from the places where those slips appear. Preserve the existing deal calculations and make cash edits update the original transaction so ledger balances and daily register totals recalculate.

## Scope

- Deal slips shown in a party ledger.
- Cash transaction slips shown in a party ledger and the daily cash register. Cash transactions include cash in/out, interest, and discounts.
- Existing deal editing is reused; this adds discoverable Edit actions and returns the user to the originating screen after save.
- Cash transaction editing supports amount, payment mode, transaction date, and remarks. The transaction identity, party, shop, transaction type, deal link, voice note, and creation time remain attached to the original record.
- Creating new slips, deleting slips, and changing party or transaction type are out of scope.

## User experience

Each eligible slip card exposes an Edit action alongside its current actions. Deal edits open the existing deal-entry screen populated from the selected deal. Cash edits open a prefilled cash-entry editor. On save, the app updates the existing transaction ID and timestamp, closes the editor, and returns to the list that launched it. Existing share-slip behavior remains available.

Edits are available from both supported list surfaces: party ledger deal/cash rows and daily register cash rows. The daily register only contains cash transactions, so deal slips are edited from party ledgers.

## Data flow and architecture

The UI passes the selected slip to an edit action. Deal edits continue through `DealEntryViewModel` and `DealRepository.saveDeal`. Cash edits pass the original `CashTransaction` to a prefilled editor and persist via an explicit repository update operation. The update must target the existing ID, preserve immutable/linkage fields, set `updatedAt`, and mark the record dirty for synchronization using the repository's established sync conventions.

Reactive repository streams remain the source of truth. Once persisted, party balances, ledger rows, and register totals update from the changed transaction. Invalid or non-positive amounts must be rejected with visible feedback; repository failures leave the editor open with an error so the user can retry.

## Navigation

Edit navigation records the originating surface (party ledger or daily register). After a successful save, return to that surface rather than navigating to Home. Deal save success from an edit also returns to the originating surface; new-deal creation keeps its current receipt-preview flow.

## Verification criteria

- Every deal slip in a party ledger has an Edit action and opens the existing editor with that deal's values.
- Every cash slip in a party ledger and daily register has an Edit action and opens a prefilled editor.
- Saving cash edits updates the same record and recalculates visible ledger and register totals.
- Editing a deal updates the existing deal and recalculates derived values through the current deal save path.
- Cancel leaves data unchanged, existing share actions still work, and save failures are visible and retryable.
- Verify with existing project build/tests and focused repository/UI checks for both edit paths.

## Alternatives considered

1. Reuse the deal editor and add a purpose-built cash-slip editor. Recommended: reuses tested deal behavior while respecting the different cash fields and persistence needs.
2. Build one shared editor for every slip. Rejected because deal settlement fields and calculations would be duplicated or awkwardly abstracted.
3. Edit fields inline on each card. Rejected because deal weights, deductions, and settlement values need the existing structured form.
