# Quotas Design System v1.1

Reference for **Quotas 1.3**, the Android widget and application. The monitoring interface prioritizes consistent cards, immediate readability of remaining quota and its reset deadline, and adding providers without changing the structure of `AgentCard`.

## Theme policy

Design specification for #89; the light palette is approved for implementation, not yet shipped or device-validated. System is the default; Dark and Light are explicit persistent overrides. The resolved theme applies to the app and standard widgets. LockStar retains its transparent, wallpaper-adaptive rendering.

## Dark palette (existing reference)

| Token | Value | Usage |
| --- | --- | --- |
| `color.background` | `#0D1117` | General background |
| `color.surface` | `#161B22` | Agent cards |
| `color.surface.elevated` | `#21262D` | Controls and secondary surfaces |
| `color.border` | `#30363D` | Dividers and outlines |
| `color.text.primary` | `#F1F5F9` | Titles and values |
| `color.text.secondary` | `#94A3B8` | Labels and metadata |
| `color.accent` | `#818CF8` | Quotas identity and interactions |

### Quota colors

Color depends on the displayed **remaining percentage** and applies consistently across providers.

| State | Remaining percentage | Color |
| --- | --- | --- |
| Normal | 50–100% | `#22C55E` |
| Warning | 20–49% | `#EAB308` |
| Critical | 1–19% | `#F97316` |
| Exhausted | 0% | `#EF4444` |
| Unavailable | Unknown | `#64748B` |

Display the percentage as text. At 0%, retain the empty track and a red marker at its start. For unknown values, show a dash and an **Unavailable** label with a gray status track.

## Light palette (approved design specification)

| Semantic token | Android resource | Light value | Role |
| --- | --- | --- | --- |
| `color.background` | `background` | `#F3F5F9` | Cool neutral page |
| `color.surface` | `surface` | `#FFFFFF` | Cards |
| `color.surface.elevated` | `surface_elevated` | `#E8EDF4` | Secondary controls and chart panels |
| `color.border` | `border` | `#CBD5E1` | Decorative dividers |
| `color.text.primary` | `text_primary` | `#172033` | Titles and numeric values |
| `color.text.secondary` | `text_secondary` | `#475569` | Secondary text |
| `color.widget.metadata` | `widget_metadata` | `#475569` | Widget labels |
| `color.accent` | `accent` | `#4F46E5` | Interactive indigo |
| `color.on.accent` | `on_accent` (new) | `#FFFFFF` | Primary button foreground |
| `color.focus` | `focus` (new) | `#4F46E5` | Focus indicator |
| `color.control.outline` | `control_outline` (new) | `#64748B` | Meaningful control boundaries |
| `color.meter.track` | `meter_track` (new) | `#E2E8F0` | Meter track |
| `color.history.drop` | `history_drop_highlight` | `#9A3412` | Chart drop highlight |

New dark aliases: on_accent #0D1117, focus #818CF8, control_outline #94A3B8, meter_track #30363D. Keep existing dark color values. Use the control outline where a boundary is essential to identifying a control; decorative borders need not satisfy 3:1. Disabled controls retain legible secondary text and a subdued surface, with disabled semantics. Dialog surfaces and text use the same semantic roles.

### Light quota states

| State | Remaining | Resource | Light color |
| --- | --- | --- | --- |
| Normal | 50–100% | `quota_normal` | `#166534` |
| Warning | 20–49% | `quota_attention` | `#854D0E` |
| Critical | 1–19% | `quota_critical` | `#9A3412` |
| Exhausted | 0% | `quota_depleted` | `#B91C1C` |
| Unavailable | Unknown | `quota_unavailable` | `#475569` |

Preserve semantic thresholds, numeric labels and reset metadata. Use text_primary for ordinary percentage labels; use state colors for meaningful graph marks and highlighted values. Do not rely on color alone. In dark mode, the existing unavailable #64748B against track #30363D has only 2.56:1 contrast; retain the legacy fill but use #94A3B8 for meaningful unavailable markers or labels. Do not substitute an exhausted state.

### Calculated contrast checks

WCAG relative luminance, opaque sRGB colors, rounded to two decimals. Light primary text on white: 16.27:1; secondary text on white: 7.58:1; primary button white on indigo: 6.29:1; dark primary button foreground: 6.34:1. Light quota colors against the light track: normal 5.78:1, warning 5.56:1, critical 5.93:1, exhausted 5.25:1, unavailable 6.15:1. Control outline on elevated light surface: 4.05:1. These checks cover selected token pairs, not complete WCAG conformance or rendered Android screens.

### Appearance settings

Add a 48 dp minimum gear action in the header, with an accessible localized Settings description. Appearance is a labeled dropdown with System / Dark / Light (French: Système / Sombre / Clair). Show the current choice, maintain focus and restore navigation on theme changes. Preserve typography, spacing and card anatomy across themes; no automatic inversion or palette-dependent layout shifts.

### Android implementation and review gates

Use semantic resource names and explicit effective-theme resolution. Android 10+; existing native Java/RemoteViews architecture. Use night-qualified resources where appropriate but explicitly resolve widget rendering for overrides; do not assume the launcher inherits the app theme. Audit hardcoded colors, drawables, provider logos, chart lines, system bars, dialogs and buttons. A theme change must not write quota history, request provider refresh or change authentication. Preserve already pinned widgets. Verify both themes, all three choices, process recreation and signed upgrade. Review rendered main screen, history, settings, dashboard and both widget sizes; test font scaling, TalkBack and contrast of actual composed colors. LockStar is a separate wallpaper-adaptive case. No Android changes are included in this design-only specification.

## Typography and dimensions

Proposed font: **Inter**, with tabular digits for percentages.

| Role | Size | Weight |
| --- | ---: | ---: |
| App title | 24 sp | 700 |
| Agent name | 23 sp (19 sp compact) | 700 |
| Remaining percentage | 24 sp (16 sp compact) | 700 |
| Quota name | 14 sp | 500 |
| Reset | 12 sp | 400 |
| Metadata | 11 sp | 400 |

| Token | Value |
| --- | ---: |
| `spacing.xs` | 4 dp |
| `spacing.sm` | 8 dp |
| `spacing.md` | 12 dp |
| `spacing.lg` | 16 dp |
| `spacing.xl` | 24 dp |
| `radius.card` | 12 dp |
| `radius.progress` | 4 dp |
| Gauge height | 8 dp (6 dp compact) |
| Agent logo size | 40 dp (29 dp compact) |
| `border.width` | 1 dp |

## Cards and agent selection

- Use the same structure for each agent: logo alongside name, returned quota windows, available reset deadlines and last successful update time.
- Support normal and compact densities. In compact mode, reduce spacing first and abbreviate deadlines. Check readability and refresh touch target at One UI widget sizes.
- Display one card at a time. When multiple providers are available, tapping the header opens agent selection. Each widget retains its choice. With one provider, do not show a chevron or selection menu.
- Distinguish disconnected, syncing, failure with cache, failure without cache and unavailable source. During sync or after failure, retain last available values and timestamp.

## App icon

The supplied [indigo ring Q](assets/quotasapp-logo.png) is the reference artwork. Adapt it into an Android adaptive icon and monochrome launcher layer.

## Integration

Preserve business logic and quota retrieval mechanisms. Demonstration data is for visual validation.

The Android application and widget share resources. Compact layout places the label, abbreviated date and percentage above each gauge. Large layout keeps dates below gauges.

Inter is bundled under the OFL license. Provider logos displayed next to names come from [Lobe Icons](https://github.com/lobehub/lobe-icons).

### Freshness and reset deadlines (1.3)

- `AgentCard` displays the last reading time and explicitly distinguishes cache, failure and refresh. After 30 minutes or after a deadline, show **Cached** at the next render. Android widgets do not redraw continuously.
- For today, show only local reset time in compact mode; otherwise include the date. A passed deadline promises neither 100% nor a locally recalculated date.
- Offer an alert in the app, disabled by default. It reports only a renewal confirmed by a reading, not an estimated deadline.

## Application buttons

Actions use `QuotasActionButton`: primary (accent background, on_accent foreground), secondary (elevated surface, control outline and primary text), and discreet logout. All variants share Inter 14 sp semibold, card radius, minimum 48 dp target, press feedback and focus outline. Labels may wrap. The component remains an Android button for TalkBack and keyboard navigation; it is not used in widgets.

### Codex sign-in

Use one primary button to request a half-height OpenAI tab. The browser can fall back to full screen. Copy and Cancel remain secondary. Diagnostic details are available on request after a failure.

### Home screen hierarchy

Only one indigo action, always first: **Codex history** when connected, **Connect my ChatGPT account** before connection, and configuration for Copilot. **Add a widget** and alert settings remain secondary regardless of connection. Logout remains discreet. This hierarchy changes neither shared-card controls nor Android widget controls.
