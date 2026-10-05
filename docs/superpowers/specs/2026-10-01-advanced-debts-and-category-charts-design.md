# Design Specification: Advanced Debts Tracker & Category Breakdown Charts

- **Project**: Telegram Finance Bot Web Dashboard
- **Date**: 2026-10-01
- **Status**: Approved for Implementation Plan

---

## 1. Executive Summary & Goals

Enhance the Telegram Finance Bot web dashboard (`dashboard/template.html`) with:
1. **Advanced Debts Tracker**:
   - Provide an **Overall State Overview** with a top-level KPI summary bar displaying Total Lent (Receivables), Total Borrowed (Payables), and the Net Outstanding Position.
   - Embed a **Minimal SVG Donut / Pie Chart** showing debt distribution across active counterparties (borrowers and lenders) with interactive hover and filter capabilities.
2. **Category Breakdown**:
   - Integrate a **Minimal Donut Chart** visualizing expense allocation percentages with the total spend displayed in the center hole.
   - Synchronize hover and click interactions between the chart arcs and the ranked category list.
3. **Design System & Aesthetics**:
   - Adhere to the Antigravity Fintech Dark Mode design system (slate/obsidian surfaces, frosted glassmorphic elevation, vibrant semantic accents, zero heavy external library bloat).

---

## 2. Architecture & Data Flow

### 2.1 Backend Data Assembly (`dashboard.py` / `db.py`)
- `dashboard.py` already passes:
  - `debts`: Aggregated per-person balance list (`person`, `net_balance`, `earliest_date`, `open_tranches_count`).
  - `debt_items`: Individual transaction entries.
  - `monthData.category_breakdown`: Map of `{ category_name: amount }`.
  - `monthData.total_spent`: Total spending in the selected timeframe.
- **Frontend Computation**:
  - Global Debt Aggregation:
    - `total_lent = sum(d.net_balance for d in debts if d.net_balance > 0)`
    - `total_borrowed = abs(sum(d.net_balance for d in debts if d.net_balance < 0))`
    - `net_position = total_lent - total_borrowed`
  - Chart Data Normalization:
    - Group counterparties and calculate segment angles (`2 * PI * (amount / total)`).
    - Top 5-6 categories/counterparties mapped to distinct neon/pastel palette tokens, with the remainder grouped under `"Others"`.

---

## 3. UI Component Specifications

### 3.1 Advanced Debts Tracker Card (`#card-debts-tracker`)

1. **Header & Actions**:
   - Title: `Debts Tracker` with badge counter of active counterparties.
   - Action Button: `+ Add Debt` (opens Add Debt Drawer).
2. **Global KPI Summary Bar**:
   - 3-column responsive grid:
     - **Lent (Owes You)**: `₹XX,XXX` (Emerald green accent `#10b981`).
     - **Borrowed (You Owe)**: `₹YY,YYY` (Rose coral accent `#f43f5e`).
     - **Net Balance**: `₹ZZ,ZZZ` (Electric Indigo `#6366f1` / Amber depending on +/-).
3. **Counterparty Donut Chart Section**:
   - Lightweight pure SVG donut chart (radius ~70px, stroke width 16px).
   - Center stat: Net position summary or total active debtors.
   - Interactive Tooltip on hover/touch displaying person name, amount, and share %.
   - Legend pills below chart with click-to-filter capability.
4. **Tab Switcher & Person List**:
   - Tabs: `Owes You (N)` | `You Owe (M)` | `All`.
   - List Items: Person cards with direct actions (`Statement / Ledger`, `Payback`, `Settle`, `+ Add Entry`).

---

### 3.2 Enhanced Category Breakdown Card (`#card-category-breakdown`)

1. **Integrated View**:
   - Side-by-side or stacked layout:
     - **Left / Top**: Minimal SVG Donut Chart with center cutout showing total period expenditure (e.g. `₹48,250`).
     - **Right / Bottom**: Ranked category progress bars with percentage badges and formatted amounts.
2. **Chart Specs**:
   - Stroke-dasharray SVG circle arcs with smooth CSS transitions.
   - Consistent semantic color tokens (`Food & Dining: #f59e0b`, `Bills & Utilities: #3b82f6`, `Shopping: #ec4899`, `Travel: #8b5cf6`, `Investments: #10b981`, `Miscellaneous: #64748b`).
3. **Interactivity**:
   - Hovering over a donut segment highlights the corresponding category row in the list.
   - Clicking a category filters the transaction ledger below to that specific category.

---

## 4. Verification & Testing Strategy

1. **Visual & Responsive Testing**:
   - Test on Desktop (wide view) and Mobile viewports (narrow drawer view).
   - Ensure zero SVG layout jitter or overflow during month switching.
2. **Data Edge Cases**:
   - Zero debts / zero expenses (clean empty-state illustration).
   - Single debt / single category (100% full circle rendering).
   - Large numbers of categories/counterparties (proper "Others" aggregation).
3. **Functional Checks**:
   - Settle, payback, and add debt operations reflect instantly in the KPI bar and donut chart.
