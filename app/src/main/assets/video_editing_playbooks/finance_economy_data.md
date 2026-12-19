# Finance, Economy, Dollar & Data Storytelling Playbook

Best for: Currency/dollar discussions, inflation, crypto, stocks, real estate, salaries, ROI, SaaS pricing, and economic news.

## Visual Identity
- **Themes:** `EMERALD_CREATOR`, `LUXURY_GOLD`, or `TECH_BLUE`.
- **Semantic Colors (STRICT):**
  - Growth / Profit / Bullish / Increase: `#00E5A3` (Emerald)
  - Crash / Loss / Bearish / Inflation Drop / Expensive Warning: `#FF4757` (Crimson)
  - Neutral / Highlight Metric: `#FFD43B` (Amber)

## Chart & Data Decision Matrix
- **Dollar / Price / Purchasing Power Dropping:** `market_trend_chart` with `chart_type="LINE_DECLINE"` or `"CANDLE_PULSE"`, `arrow_direction="DOWN"`, `highlight_text="-28%"` (or exact spoken figure!), placed opposite the speaker's face.
- **Growth / Revenue / Profit Rising:** `market_trend_chart` with `chart_type="LINE_RISE"`, `arrow_direction="UP"`, `CASH_CHIME` SFX.
- **Comparing Two Prices / Years / Returns:** `metric_comparison_bars` (`COMPARE_DUAL_BAR` for 2 items, `BAR_VERTICAL` for 3–5, `BAR_HORIZONTAL` for rankings).
- **Exact Percentage or Risk Score:** `DONUT_PROGRESS` (percentages) or `SEMI_GAUGE` (risk/fear/greed dial meter).
- **Dramatic Number Callout Without Chart:** `number_counter_pop` (`$0 -> $499`, `0 -> 85%`).
- **Crash Emphasis Shape:** Pair a brief `ARROW_DECLINE` draw-on shape next to a key photo/headline when you don't need a full chart card.

## Pacing Rules
- Hold completed charts at least **1.4s** after `draw_end_fraction` completes so viewers can actually read the numbers.
- Avoid placing charts over faces or bottom subtitle lanes; use `x_fraction=0.72` (16:9) or `x_fraction=0.50, y_fraction=0.23` (9:16).
