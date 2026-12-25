# Qashy design

Approved on 2026-12-25 for version 0.1.0. The screens in [`design/`](design/) come from the [interactive preview](https://claude.ai/artifact/9N3v2y1CArF3apGrwPwR8X) and use made-up sample data.

## Product

- Android only, Android 16 (API 36) and up, in Kotlin and Jetpack Compose.
- For the owner's own devices.
- Records expenses only. No accounts or income.
- Several currencies, with automatic exchange rates.
- Optional sync between devices over Wi-Fi or Bluetooth, with no outside relay.
- Data export and widgets.
- English only for now, with layouts that make Hebrew and right-to-left easy to add.

## Look

Material 3 underneath, with custom budget visuals, swipe rows and sheets. Large corners, springy motion, and reduced motion respected. Numbers use Bricolage Grotesque and text uses Figtree.

Accents, with the color drawn on top of each:

| Accent | Color | On accent |
| --- | --- | --- |
| Soft blue (default) | `#8592FF` | `#070B33` |
| Marigold | `#FFB627` | `#2A1B00` |
| Jade | `#34CF9E` | `#042A1D` |
| Orchid | `#D896F7` | `#2C0A3D` |

| Token | Dark | Light |
| --- | --- | --- |
| Background | `#0B2130` | `#F1F5F6` |
| Card | `#133144` | `#FFFFFF` |
| Well | `#112C3D` | `#DFE9ED` |
| Sheet | `#15384C` | `#FFFFFF` |
| Navigation bar | `#0F2939` | `#E5EDF0` |
| Text | `#EAF4F6` | `#0C2430` |
| Muted text | `#9DBAC4` | `#47616D` |
| Line | `#2A5164` | `#C6D6DC` |
| Pill | `#23495D` | `#C4DAE1` |
| Over budget | `#FF8E7E` | `#B3311E` |

## Navigation

Four tabs: Home, Budget, Subs, Settings. Home has an add button for an expense, and Subs has one for a subscription.

## Home

- The chosen budget: what is left, a per-day figure, and a ring with an even-pace mark. A tank and day bars are other looks, picked in Settings.
- With no budget: what was spent this month and a prompt to create one.
- "Due now": subscription charges waiting, each with Mark paid and Skip.
- Expenses grouped by day.

## Adding an expense

- A sheet that drags down to close.
- The keypad is a calculator with `+`, `−` and `%`, evaluated left to right. A percentage applies to the total so far, so `50 + 3%` is `51.50`.
- A category is required. It is picked from a sideways-scrolling row of cards, icon above name, with a card for a new one.
- A name and a logo are optional. The currency can be changed.

## Budgets

- Periods: week, month, or custom (start and end dates, optionally repeating).
- A budget counts all spending unless it is limited to some categories.
- Tapping a budget on the Budget tab shows it on Home.

## Subscriptions

- Cycles: weekly, monthly, yearly, or custom.
- A charge becomes an expense only when marked paid. Mark paid also works before the due date. Skip drops that one charge.
- The tab is a timeline: the monthly or yearly total, a bar of paid against still to pay, a six-month comparison, then charges by date (due now, next 7 days, later this month, next month, paused).
- The comparison covers subscription spending only. Tapping a month compares this month with it.

## Categories

- Add, rename and delete, each with its own icon, brand logo or image.
- Deleting a category moves its expenses to one you pick.

## Gestures

- Swipe left to delete, with undo.
- Swipe right on an expense to log it again, or on a subscription to pause or resume it.
- Tapping a row edits it. The preview does not show editing.

## Logos

- Bundled in the app. No logo service is contacted.
- Soft tint: a light wash of the brand color behind the mark. Brands without a known color get a plain tile.
- About 4,300 with a color, from [Simple Icons](https://simpleicons.org) (CC0) and SVG Logos by gilbarbara (CC0).
- About 14,500 plain ones, mostly Arcticons line icons (CC BY-SA 4.0), with gaps filled from Font Awesome Brands (CC BY 4.0), CoreUI Brands (CC0) and Boxicons (MIT). Many of these are ordinary apps.
- Counts are by name and approximate. The bundle adds about 6 MB.
- The app needs a credits screen for these licences. The logos remain their owners' trademarks.
- Anything missing can use your own image.

## Not decided

- Sync protocol, exchange rate source, export format and widgets. The code decisions made so far are in [`../android/README.md`](../android/README.md).
- Settings beyond theme, accent, budget look and categories are placeholders in the preview (haptics, home currency, month start, sync, export).
- Multiply and divide on the keypad are not part of this design.
