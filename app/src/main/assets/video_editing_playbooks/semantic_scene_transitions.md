# Semantic Scene Transitions & Dual-Frame Choreography

Use this playbook whenever a speaker moves from one thought, chapter, site, tip, or scene to the next — especially in YouTube explainers, Top-Lists, tech demos, hype edits, and story arcs.

## 1. Detect Spoken Transition Pivots (Transcript-First!)
Scan `video_transcribe_audio` segments and place a transition **right on the beat/pause where the next section begins**:

| Spoken Trigger (Persian) | Spoken Trigger (English) | Recommended Dual-Frame Transition |
|---|---|---|
| بریم که / بزن بریم / بریم سراغ | Let's go / Let's dive in / Let's jump into | `CIRCLE_CAROUSEL_LEFT` or `PORTAL_ZOOM_CARD` |
| سایت اول / نکته دوم / مورد بعدی / شماره ۳ | First tool / Tip #2 / Next up / Number three | `CIRCLE_CAROUSEL_LEFT` / `STACK_DECK_SLIDE` |
| حالا ببینیم / مقایسه کنیم / برعکسش | Now let's compare / On the other hand | `CARD_FLIP_3D` or `CUBE_ROTATE` |
| این صحنه / خاطره / ماجرا / سال ... | Back in... / The story goes / One day | `FILMSTRIP_SLIDE` or `POLAROID_SWIPE` |
| حقیقت اینه / پرده برداریم / راز اصلی | Here's the truth / The big reveal | `SPLIT_CURTAIN` or `IRIS_CIRCLE_REVEAL` |
| یک دفعه / شوکه شدم / انفجار / نکته اصلی | Suddenly / Plot twist / Wait for it | `CUBE_ROTATE` + `EPIC` or `COMEDY` mood |

## 2. Match Mood & Paired VFX/SFX Automatically
Always set `mood` and `paired_fx: true` (or use `apply_macros` with `scene_pivot_transition`):

- **`CLEAN` (YouTuber / Explainer / Tutorial):** `CIRCLE_CAROUSEL_LEFT`, `STACK_DECK_SLIDE`, `CARD_FLIP_3D` — subtle glass rim, soft shadow, clean `WHOOSH`.
- **`EPIC` (Trailer / Hype / Motivation Climax):** `PORTAL_ZOOM_CARD`, `SPLIT_CURTAIN`, `CUBE_ROTATE` — shockwave ring, flash crest, `WHOOSH + BOOM_SOFT`, landing `MICRO_SHAKE`.
- **`ENERGETIC` (Viral Reels / Fitness / Listicle):** `CIRCLE_CAROUSEL_RIGHT`, `IRIS_CIRCLE_REVEAL`, `POLAROID_SWIPE` — radial speed streaks, `WHOOSH + POP`, landing `PUNCH_IN_ZOOM`.
- **`TECH` (AI / Coding / SaaS / Gaming):** `CUBE_ROTATE`, `CARD_FLIP_3D`, `SPLIT_CURTAIN` — pulsing corner HUD brackets, `WHOOSH + GLITCH_ZAP`.
- **`CINEMATIC` (Vlog / Documentary / Travel):** `FILMSTRIP_SLIDE`, `POLAROID_SWIPE`, `IRIS_CIRCLE_REVEAL` — warm anamorphic horizontal flare, `RISER + WHOOSH`.
- **`COMEDY` (Meme / Punchline / Reaction):** `POLAROID_SWIPE`, `CARD_FLIP_3D` — comic pop ticks, `DRAMATIC_THUD`, tight `PUNCH_IN_ZOOM`.

## 3. Recommended Macro Usage
Prefer `scene_pivot_transition` inside `apply_macros` for zero-drift multi-layer pivots:
```json
{
  "macro": "scene_pivot_transition",
  "at_ms": 8400,
  "start_ms": 8400,
  "end_ms": 10600,
  "transition_type": "CIRCLE_CAROUSEL_LEFT",
  "mood": "ENERGETIC",
  "backdrop_style": "DARK_BLUR",
  "label": "سایت شماره ۱",
  "reason": "pivot: بریم که بهت سه سایت خفن معرفی کنم"
}
```

## 4. Pacing & Restraint Rules (CRITICAL)
- **Cooldown:** Space dual-frame transitions at least **5–8 seconds apart** (1–3 per short Reel, 3–6 per 60s YouTube video). Never trigger back-to-back spinning transitions on every sentence.
- **Duration sweet spot:** Keep dual-frame spins between **520ms and 760ms** (snappy & readable). Only use `800–1100ms` on dramatic cinematic or documentary chapter shifts.
- **Backdrop choice:** Use `DARK_BLUR` for natural YouTube/vlog edits, `GRADIENT_GLOW` for tech/cyber/hype themes, and `SOLID_DARK` for minimal documentary looks.
- **Alternate directions:** If using `CIRCLE_CAROUSEL_LEFT` for item #1, optionally use `STACK_DECK_SLIDE` or `CARD_FLIP_3D` for item #2 so the video feels handcrafted by a senior editor.
