# Advanced Debts Tracker, Category Charts & Transaction Edit Fix Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix the transaction category editing persistence bug for SSO/UUID users, add an Advanced Debts Tracker with a global KPI summary bar & interactive counterparty donut chart, and integrate a minimal expense allocation donut chart into the Category Breakdown card.

**Architecture:** 
1. Fix backend SQL `update_transaction_fields` WHERE clause in `db.py` to match the authentication resolution logic (`user_uuid` or `telegram_user_id`).
2. Add pure SVG responsive Donut Chart rendering engine directly inside `dashboard/template.html` (zero external npm dependencies, lightweight, ultra-crisp SVG vector rendering).
3. Enhance `renderDebts()` with a 3-metric KPI bar (Lent, Borrowed, Net Position) and dynamic Donut slice visualization with interactive tooltips.
4. Enhance `renderCategoryBreakdown()` with a matching SVG Donut Chart displaying total period expenditure in the center hole and linked hover highlights.

**Tech Stack:** Python 3.11+, SQLite, Vanilla HTML5 / Pure SVG, CSS Glassmorphism (Antigravity Fintech Dark Theme), JavaScript ES6.

---

## Global Constraints
- Target Files: `/Users/appworx/Desktop/ai-play-ground/telegram-finance-bot/db.py` and `/Users/appworx/Desktop/ai-play-ground/telegram-finance-bot/dashboard/template.html`.
- No new heavy JS charting libraries (maintain fast load speeds, use native SVG geometry `<circle stroke-dasharray>`).
- Keep full backwards compatibility with existing Telegram Bot commands and desktop/mobile web views.

---

### Task 1: Fix Transaction Category Edit & Update Persistence in `db.py`

**Files:**
- Modify: `/Users/appworx/Desktop/ai-play-ground/telegram-finance-bot/db.py:1525-1605`
- Test: `/Users/appworx/Desktop/ai-play-ground/telegram-finance-bot/tests/test_update_transaction.py`

**Interfaces:**
- Consumes: `update_transaction_fields(telegram_user_id: Any, tx_id: int, category: Optional[str], ...)`
- Produces: Correct SQL update statement matching either `user_uuid = ?` or `telegram_user_id = ?`.

- [ ] **Step 1: Write test reproducing category edit bug for UUID/SSO users**

```python
import pytest
import db

def test_update_transaction_fields_uuid_user():
    # Setup test transaction with user_uuid
    user_uuid = "usr_test_12345"
    tx_id = db.add_transaction(telegram_user_id=0, amount=150.0, category="Miscellaneous (Needs)", counterparty="Test Store", user_uuid=user_uuid)
    
    # Update category to Entertainment & Leisure
    success = db.update_transaction_fields(telegram_user_id=user_uuid, tx_id=tx_id, category="Entertainment & Leisure", bucket="WANTS")
    assert success is True
    
    # Verify transaction in DB has the updated category
    conn = db.get_connection()
    c = conn.cursor()
    c.execute("SELECT category, bucket FROM transactions WHERE id = ?", (tx_id,))
    row = c.fetchone()
    conn.close()
    
    assert row["category"] == "Entertainment & Leisure"
    assert row["bucket"] == "WANTS"
```

- [ ] **Step 2: Run test to verify it fails**

Run: `pytest tests/test_update_transaction.py -v`  
Expected: FAIL (or category mismatch because SQL query didn't update row).

- [ ] **Step 3: Fix `update_transaction_fields` in `db.py`**

In `db.py`:
```python
    query = f"UPDATE transactions SET {', '.join(fields)} WHERE id = ? AND ((user_uuid IS NOT NULL AND user_uuid = ?) OR (telegram_user_id != 0 AND telegram_user_id = ?))"
    params.extend([tx_id, u_uuid, tg_id])
    
    cursor.execute(query, tuple(params))
    conn.commit()
    conn.close()
    return True
```

- [ ] **Step 4: Run test to verify it passes**

Run: `pytest tests/test_update_transaction.py -v`  
Expected: PASS

- [ ] **Step 5: Commit changes**

```bash
git add db.py tests/test_update_transaction.py
git commit -m "fix(db): ensure update_transaction_fields correctly updates rows for user_uuid"
```

---

### Task 2: Implement Advanced Debts Tracker (KPI Summary Bar + Counterparty Donut Chart)

**Files:**
- Modify: `/Users/appworx/Desktop/ai-play-ground/telegram-finance-bot/dashboard/template.html:2230-2260` (HTML) and `3950-4050` (JS)

**Interfaces:**
- Consumes: `data.debts` and `data.debt_items`
- Produces: KPI Grid (`#debts-kpi-summary`), SVG Donut (`#debts-donut-chart`), and Person Cards list with active filtering.

- [ ] **Step 1: Add KPI Summary Bar and Donut Container to `#card-debts-tracker` in HTML**

In `dashboard/template.html`:
```html
<div class="card" id="card-debts-tracker">
    <div class="card-header" style="margin-bottom: 0.75rem; display: flex; justify-content: space-between; align-items: center;">
        <h2 class="card-title">
            <svg width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" d="M12 4.354a4 4 0 110 5.292M15 21H3v-1a6 6 0 0112 0v1zm0 0h6v-1a6 6 0 00-9-5.197M13 7a3 3 0 11-6 0 3 3 0 016 0z"/></svg>
            Debts Tracker <span id="debts-count-badge" class="badge-counter"></span>
        </h2>
        <div style="display: flex; gap: 0.4rem; align-items: center;">
            <button class="filter-pill" onclick="openAddDebtDrawer()" style="padding: 0.25rem 0.65rem; font-size: 0.75rem; cursor: pointer; border-color: var(--accent-primary); color: var(--accent-primary); font-weight: 600;">+ Add Debt</button>
            <button class="card-toggle-btn" id="btn-toggle-card-debts-tracker" onclick="toggleCardSection('card-debts-tracker')">▼</button>
        </div>
    </div>
    
    <div id="card-debts-tracker-body" class="card-content-collapsible">
        <!-- Global KPI Summary Bar -->
        <div class="debts-kpi-grid" id="debts-kpi-summary"></div>

        <!-- Counterparty Donut Chart Section -->
        <div class="debts-chart-container" id="debts-chart-wrapper" style="display: none;">
            <div style="position: relative; width: 140px; height: 140px; margin: 0 auto;">
                <svg id="debts-donut-svg" viewBox="0 0 100 100" class="minimal-donut"></svg>
                <div id="debts-donut-center" class="donut-center-label"></div>
            </div>
            <div id="debts-donut-legend" class="donut-legend-container"></div>
        </div>

        <div class="widget-tabs" style="margin-top: 0.85rem;">
            <div class="widget-tab active" id="debt-tab-receive" onclick="setDebtTab('receive')">Owes You</div>
            <div class="widget-tab" id="debt-tab-pay" onclick="setDebtTab('pay')">You Owe</div>
        </div>

        <div class="debt-list" id="debt-list-container"></div>
    </div>
</div>
```

- [ ] **Step 2: Update `renderDebts()` in JS to compute totals and draw the SVG Donut**

In `template.html`:
```javascript
function renderDebts() {
    const debts = data.debts || [];
    const debtItems = data.debt_items || [];
    
    // 1. Calculate Global KPI Totals
    let totalLent = 0;
    let totalBorrowed = 0;
    debts.forEach(d => {
        if (d.net_balance > 0) totalLent += d.net_balance;
        else if (d.net_balance < 0) totalBorrowed += Math.abs(d.net_balance);
    });
    const netPosition = totalLent - totalBorrowed;

    // Render KPI Bar
    const kpiContainer = document.getElementById("debts-kpi-summary");
    if (kpiContainer) {
        const netColor = netPosition >= 0 ? "var(--color-savings)" : "var(--color-wants)";
        kpiContainer.innerHTML = `
            <div class="debt-kpi-item">
                <span class="debt-kpi-label">Owed to You</span>
                <span class="debt-kpi-val" style="color: var(--color-savings);">${formatCurrency(totalLent)}</span>
            </div>
            <div class="debt-kpi-item">
                <span class="debt-kpi-label">You Owe</span>
                <span class="debt-kpi-val" style="color: var(--color-wants);">${formatCurrency(totalBorrowed)}</span>
            </div>
            <div class="debt-kpi-item">
                <span class="debt-kpi-label">Net Balance</span>
                <span class="debt-kpi-val" style="color: ${netColor};">${netPosition >= 0 ? '+' : ''}${formatCurrency(netPosition)}</span>
            </div>
        `;
    }

    // 2. Render Donut Chart for Current Active Tab Counterparties
    renderDebtsDonut(debts, currentDebtTab);

    // 3. Render Filtered List Cards
    ...
}
```

- [ ] **Step 3: Verify Debts KPI & Donut in browser/automated tests**

- [ ] **Step 4: Commit changes**

```bash
git add dashboard/template.html
git commit -m "feat(dashboard): add KPI overview and SVG donut chart to Debts Tracker"
```

---

### Task 3: Implement Minimal Donut Chart in Category Breakdown

**Files:**
- Modify: `/Users/appworx/Desktop/ai-play-ground/telegram-finance-bot/dashboard/template.html:2210-2225` (HTML) and `3270-3310` (JS)

**Interfaces:**
- Consumes: `monthData.category_breakdown` and `totalSpent`
- Produces: Integrated Category Donut Chart (`#category-donut-svg`) + synchronized hover highlights with progress bars.

- [ ] **Step 1: Add SVG Donut layout to `#card-category-breakdown`**

In `template.html`:
```html
<div class="card" id="card-category-breakdown">
    <div class="card-header" style="display: flex; justify-content: space-between; align-items: center;">
        <h2 class="card-title">
            <svg width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" d="M19 11H5m14 0a2 2 0 012 2v6a2 2 0 01-2 2H5a2 2 0 01-2-2v-6a2 2 0 012-2m14 0V9a2 2 0 00-2-2M5 11V9a2 2 0 012-2m0 0V5a2 2 0 012-2h6a2 2 0 012 2v2M7 7h10"/></svg>
            Category Breakdown
        </h2>
        <button class="card-toggle-btn" id="btn-toggle-card-category-breakdown" onclick="toggleCardSection('card-category-breakdown')">▼</button>
    </div>
    <div id="card-category-breakdown-body" class="card-content-collapsible">
        <div class="category-breakdown-layout">
            <!-- Left/Top: Minimal Donut Chart -->
            <div class="category-donut-wrapper">
                <div style="position: relative; width: 130px; height: 130px; margin: 0 auto;">
                    <svg id="category-donut-svg" viewBox="0 0 100 100" class="minimal-donut"></svg>
                    <div id="category-donut-center" class="donut-center-label"></div>
                </div>
            </div>
            <!-- Right/Bottom: Ranked Progress Bars -->
            <div class="category-list" id="category-list-container"></div>
        </div>
    </div>
</div>
```

- [ ] **Step 2: Update `renderCategoryBreakdown()` in JS with SVG arc generation & hover links**

In `template.html`:
```javascript
function renderCategoryBreakdown(breakdown, totalSpent) {
    const container = document.getElementById("category-list-container");
    const svg = document.getElementById("category-donut-svg");
    const center = document.getElementById("category-donut-center");
    ...
    // Build pure SVG circle segments with stroke-dasharray
    // Map slice hover to highlight category row
}
```

- [ ] **Step 3: Verify Category Donut and hover interaction across all month filters**

- [ ] **Step 4: Commit changes**

```bash
git add dashboard/template.html
git commit -m "feat(dashboard): add minimal SVG donut chart to Category Breakdown card"
```

---

### Task 4: End-to-End System Verification & Launchd Reload

**Files:**
- Verify: Full dashboard responsiveness, Category edits persistence, Debts KPI totals, and chart rendering.

- [ ] **Step 1: Run complete test suite**

Run: `pytest tests/ -v`

- [ ] **Step 2: Reload launchd service for Telegram Finance Bot**

```bash
launchctl unload ~/Library/LaunchAgents/com.antigravity.telegram-bot.plist
launchctl load ~/Library/LaunchAgents/com.antigravity.telegram-bot.plist
```

- [ ] **Step 3: Verify live dashboard rendering via browser or curl API**

- [ ] **Step 4: Commit and push changes to git remote**
