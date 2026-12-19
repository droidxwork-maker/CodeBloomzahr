# Top-List & Countdown Playbook

## Visual Identity
- **Recommended Theme:** `EMERALD_CREATOR` or `GAMING_FIRE` for energetic rankings.
- **Subtitle Style:** `REELS_BOLD` or `KARAOKE_POP` with `WORD_POP` animation.
- **Progress Bar:** Enabled (`TOP`, `auto_sync_color=true`) — viewers track how many items remain.

## Editing Beats
1. **Title Hook:** `hook_slam` (`omit_subtitles=true`) with bold count title (e.g. "Top 5 AI Tools").
2. **Every Ranked Entry:** Use `chapter_title_card` macro with `chapter_number="05"` down to `"01"`, alternating `WHIP_PAN_LEFT` and `SLIDE_WIPE_RIGHT` transitions + `COUNTDOWN_BEEP` before `#1`!
3. **The #1 Reveal:** Add a brief `RISER` SFX (900ms before reveal), transition with `FLASH_WHITE` or `ZOOM_PUNCH_BLUR`, drop `DRAMATIC_THUD`, then show `CONFETTI_BURST` or `SPARKLE_BURST`.
4. **Pacing:** Auto-cut silences > `600ms`. Keep each point visually distinct with a matching icon from `video_list_graphic_assets`.
