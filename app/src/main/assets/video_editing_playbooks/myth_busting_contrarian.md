# Myth-Busting, Mistakes & Contrarian Hooks Playbook

Best for: Debunking common beliefs (*"You don't need math or English to learn AI"*, *"Stop doing this mistake"*, *"3 lies everyone believes"*).

## Core Visual Grammar (Multi-Stage Choreography)
1. **Setup Phase (Enter):** As soon as the speaker names the myth(s), reveal 1–3 sleek `GLASS_CARD` or `MYTH_BADGE` cards flanking the speaker's face (`myth_bust_cards` macro).
2. **Reading Pause (Hold):** Hold cleanly for **1.0s to 1.8s** (match the speaker's actual spoken beat — use STT timestamps!).
3. **The Twist / Rejection (Stamp):** Exactly on the negative word (*"don't"*, *"never"*, *"wrong"*, *"اصلاً نیازی نداری"*, *"اشتباهه"*):
   - Card dims slightly (`dim_on_stamp=true`).
   - Animated **`REJECT_X`** (or **`STRIKETHROUGH`**) sketches smoothly in crimson (`#FF4757`) right over every myth card.
   - Trigger `GLITCH_ZAP` or soft `DRAMATIC_THUD` SFX (volume `0.45–0.58`).
4. **Synced Exit:** Set the exact same `end_ms` across all myth cards so they fade away together cleanly once the sentence ends — NEVER leave dead crossed-out cards lingering into the next topic!
5. **The Replacement Truth:** Right after the myth fades, reveal the true answer using `kinetic_statement(mode="HIGHLIGHT_WIPE")` or `pro_con_split` / `CHECKLIST_ITEM` with emerald (`#00E5A3`) `APPROVE_CHECK` stamp!

## Exact Macro Example
```json
{
  "macro": "myth_bust_cards",
  "start_ms": 4200,
  "end_ms": 7600,
  "labels": ["ریاضی", "زبان انگلیسی"],
  "stamp_delay_ms": 1500,
  "card_style": "GLASS_CARD",
  "stamp_type": "REJECT_X",
  "stamp_color_hex": "#FF4757"
}
```
