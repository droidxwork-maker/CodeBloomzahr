# Product Review & Unboxing Playbook

## Visual Identity
- **Recommended Theme:** `LUXURY_GOLD` (premium hardware/lifestyle), `TECH_BLUE` (gadgets/phones), or `MINIMAL_CLEAN` (beauty/fashion).
- **Subtitle Style:** `MODERN_CLEAN` or `TWO_TONE_DUO` with `BLUR_FADE` or `POP`.
- **Progress Bar:** Enabled (`BOTTOM`, `auto_sync_color=true`) so it mirrors the theme accent cleanly.

## Editing Beats
1. **Reveal Shot (0–3s):** `hook_slam` or `CAMERA_SHUTTER` SFX + `FLASH_WHITE` transition on the first crisp product close-up.
2. **Price Mention:** Use `number_counter_pop` with `prefix="$"` (or `suffix=" تومان"`) — automatically triggers `CASH_CHIME` SFX.
3. **Feature Specs:** Use `GLASS_CARD` or `STAT_KPI` callouts placed in ML Kit safe zones away from the product/hands.
4. **Close-Up Detail:** Apply `pip_spotlight` aimed at the exact port, lens, or screen highlight coordinate confirmed by Vision grid analysis.
5. **Verdict / Rating:** Finish with `star_rating_meter` macro (`score` out of `10`) + `SUCCESS_CHORD` + `CONFETTI_BURST` (only if score >= 8.5).
