# Apricot Native — Orchard Mist

Locked palette for the Peanuts interaction shell with **light and dark**
(system night mode).

Open [`brand-board.html`](brand-board.html) for marks and UI previews.

## Tokens

| Role | Light | Dark |
|------|-------|------|
| Background | `#EEF2F0` mist | `#121614` |
| Card / sheet | `#F7F9F8` | `#1C221F` |
| Stroke | `#D5DDD8` | `#2A332E` |
| Tonal tint | `#FFE0D0` | `#3A2A22` |
| Primary (CTA) | `#FF6B35` apricot | `#FF6B35` |
| Primary deep | `#E04E1C` | `#E04E1C` |
| On primary | `#1A100C` | `#1A100C` |
| Text | `#14110F` | `#F5F1EA` |
| Text muted | `#5C6B63` | `#A89A8C` |
| Accent | `#E04E1C` | `#FF6B35` |
| Leaf / success | `#2F6B4F` | `#7FC79A` |

In-game Look: grey sheets unchanged; focus ring `#FF6B35`.

## Code map

- `PocketUi.java` + `res/values{,-night}/colors.xml` — launcher tokens
- `frontend/src/menu.rs` + `peanuts_ingame.xml` / `pil_layout_*.xml` — Look focus
- APK label / About / toolbar strings — **Apricot Native**
- Save archive wire format still says `Pocket Native` (compat)

## Follow-ups

- Adaptive mipmap / wordmark SVG shipping
- Optional `applicationId` rename for side-by-side install
