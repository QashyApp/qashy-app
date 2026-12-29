# Qashy design

Approved on 2026-12-25 for version 0.1.0, first setup included. The screens in [`design/`](design/) come from the [interactive preview](https://claude.ai/artifact/9N3v2y1CArF3apGrwPwR8X) and use made-up sample data.

## Product

- Android only, Android 13 (API 33) and up, in Kotlin and Jetpack Compose.
- For the owner's own devices.
- Records expenses only. No accounts or income.
- Several currencies, with automatic exchange rates.
- Optional sync between devices on the same Wi-Fi, with no outside relay. See [Sync](#sync).
- Data export and widgets.
- English only for now, with layouts that make Hebrew and right-to-left easy to add. Mirroring is off until there is a right-to-left language to show, so a phone set to Hebrew sees the app left to right.
- Upright on phones. Tablets and unfolded foldables may turn, and the screens keep to a centred column there.

## Look

The logo is [`brand/qashy-mark.svg`](brand/qashy-mark.svg), and [`brand/qashy-app-icon.svg`](brand/qashy-app-icon.svg) is the icon from the earlier app.

Material 3 underneath, with custom budget visuals, swipe rows and sheets. Large corners, springy motion, and reduced motion respected. Numbers use Bricolage Grotesque and text uses Figtree.

The theme is Dark (default), Light, or Same as phone, which follows the phone's dark theme.

The app's shape is the owner's to choose, under Settings, Appearance, with the theme, the accent and the budget look. A choice takes hold at once, gliding from the old one, and is kept on the device and in its backups.

- Style: Flat (default) or Glass (see below), and under Glass, Clear (default) or Tinted, Bending: Low, Medium (default) or High, Letters and icons: Change at once (default) or Follow the glass, and Edges: Bright, Soft (default) or Faint.
- Corners: Round (default), Soft or Sharp.
- Spacing: Roomy (default) or Compact, for the screens. Sheets stay as they are.
- Bar: Dock (default), fixed to the bottom edge, or Pill, floating above it while the screen scrolls underneath.
- + button: Corner (default), Beside the pill, or Middle, in the bar. Wherever it sits, only Home and Subs have it: it adds an expense on Home and a subscription on Subs. Budget has its own New budget button. Under Appearance a Beside or Middle + stays, to show where it sits. On a tab without it the bar is a plain one: the pill takes the whole width and a middle + leaves no gap, and the change glides. Beside needs the pill, so a dock shows it in the corner.
- Names under the bar's icons: shown (default) or hidden. With large text they shrink a little to fit, and are left out only where they cannot.
- Swipes: what each way does, set for expenses, budgets and subscriptions separately (see Gestures).

### Looks

At the top of Appearance are whole looks to put on in one tap: Flat and Glass, as setup offers them, then the ones saved on this device. A saved look keeps everything under Appearance but the swipes and Home's order.

- Save this look keeps what is on, named "My look" and a number. It rests while what is on is saved already.
- There is no limit. The looks fill two rows, and past that both run on to the side as one strip, with a soft shadow at a side that has more.
- Holding a saved look renames or deletes it. Delete has Undo.
- Random mix picks everything a saved look keeps by chance, with Light or Dark as the theme. Undo goes back to what was on before mixing, and leaves once a saved look is put on.
- Saved looks are kept in backups. Restoring a backup made before there were any keeps the device's own.

### Glass

In Light, three soft lights lie behind the screens. In Dark, Appearance picks what lies there: Deep water (default), a plain deep color; Night, nearly black with a faint light at the top; or One light, a single light in the accent. Cards, keys and buttons are see-through with a thin lit edge, as bright as Edges says. Under Follow the glass, the letters and icons of a pick-one row and the bar change color only where its drop lies, a finger taking the drop along feels a light tick for each it passes, and a choice it lands on clicks. Only what floats bends or blurs what is under it: the bar, the + on it or in the corner, the Undo line and sheets. Sheets are frosted: the screen behind one blurs. The bar and the + blur only a little, so that the bending at their edges shows, and Bending sets how far it goes.

- The drop that marks a tab can be held and drawn along the bar; it lifts into a lens and lands on the tab it is let go on. The drop behind a pick-one row can be drawn across it the same way.
- Whatever is pressed swells a little, lights up under the finger and bends what is there, then wobbles back. A switch's thumb lifts into a lens while it is held or moving.
- Clear shows more of what is behind the floating pieces; Tinted is nearer solid. Words on them stay readable over anything.
- The sheet the + opens, for a new expense or subscription, grows out of the +, and goes back into it when it is closed with a tap outside, back or its button. Dragged down, it leaves downwards like any sheet, and editing slides up as before.
- In battery saver, the floating pieces and sheets are solid instead. With animations reduced, the drops jump rather than glide.
- The lock screen and first setup are glass too. Widgets let the wallpaper through and have a lit edge, but cannot blur it: they are more solid than cards in the app, more so under Tinted, and light words on them have a soft shadow.

The bar stays on screen under Appearance, so that its choices show there. The line that says what just happened, with Undo, sits above the bar on whichever screen is up.

When a change alters Home's figure, a budget's remainder or the Subs total, it counts to the new value. A small vibration confirms a save, a delete and Mark paid; it follows the phone's touch feedback setting.

Accents, with the color drawn on top of each:

| Accent | Color | On accent |
| --- | --- | --- |
| Soft blue (default) | `#8592FF` | `#070B33` |
| Marigold | `#FFB627` | `#2A1B00` |
| Jade | `#34CF9E` | `#042A1D` |
| Orchid | `#D896F7` | `#2C0A3D` |
| Aqua | `#3FD3E8` | `#04262B` |
| Lime | `#B7E04B` | `#1C2600` |
| Tangerine | `#FF9650` | `#2E1200` |
| Rose | `#FF92C2` | `#3A0620` |
| Sand | `#E4C9A0` | `#2B1F0A` |

Then comes Material You: the whole app and the widgets take their surfaces, text and accent from the phone's wallpaper colors, and follow a change of wallpaper. Over budget stays red.

Last is a color picker for any accent. The background can be tinted the same way, with a few ready colors or any other. A color too faint to see on what is behind it is drawn a step lighter or darker, and in Light the accent's rings, bars and outlines are drawn darker than its buttons.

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
| On over budget | `#2A0A05` | `#FFFFFF` |
| Over budget wash | `#4A2F35` | `#F7DEDA` |
| On the wash | `#FFD9D3` | `#4A1008` |

## Navigation

Four tabs: Home, Budget, Subs, Settings. Home has an add button for an expense, and Subs has one for a subscription, unless the button is part of the bar (see Look). Content that scrolls fades out under the status bar.

## First setup

Shown on first launch (screens `12` to `18` in [`design/`](design/)).

1. Welcome: the logo, large, in the accent color across the top, then the name, "Your spending, kept on your phone.", Get started, Restore a backup, and Copy from another device.
2. Home currency: shekel, dollar, euro, pound or another. Totals show in it.
3. Lock: Standard or Password lock.
4. Password, only for Password lock.
5. First budget: week or month, with preset amounts, larger for currencies such as yen. It can be skipped.
6. Choose your look (below).
7. A summary and a button to add the first expense.

Restoring a backup from Welcome skips the currency, the first budget and the look, which come from the file: the lock, then the summary. Copying from another device skips the currency and the budget: the lock, then the look.

### Choose your look

- Flat: solid cards and a docked bar. Glass: glass cards, a floating bar and the + beside it. Each changes only the style, the bar and the +.
- Choose yourself: a second page with everything under Appearance except swipes and arranging Home, then Save. The bar and the + sit at its foot as they are chosen, to be seen and not pressed. Leaving it without saving puts things back.
- A choice shows at once, on the page it is made on.
- Whoever set Qashy up before this existed is shown the same page once, after unlocking, where Flat is the look they have. Someone already on Glass is not asked.

## Lock

The choice belongs to one device. It is made in first setup and can be changed in Settings.

- **Standard** (default): the device's own encryption, with an optional biometric lock in front of the app.
- **Password lock**: a second encryption that only the password opens. The password is at least 8 characters, typed twice, with a strength meter. Biometric unlock is optional, and is offered while the password is set. There is no reset. Reminders and widgets can reach past it, each behind its own switch.

With either lock on:

- Qashy locks after it has been left for one minute. Right away and five minutes are the other choices.
- The lock screen is ready without a tap: the fingerprint prompt opens by itself, and with a password and no fingerprint unlock the keyboard does.
- The Standard lock also accepts the phone's PIN.
- A forgotten password: the lock screen offers to erase everything and start over, after typing a confirmation.
- Under Password lock the records are closed when the time away runs out, not only on the next visit.
- If the settings are lost or damaged while the records are there, nothing shows before the phone's fingerprint or PIN (on a phone with a screen lock), or the password. Qashy then asks for the home currency. The Standard lock comes back on, and reminders and widgets past a password stay off until chosen again.
- Erasing also drops everything that was open or half typed.

Two switches work with or without a lock: hide Qashy's preview among recent apps (on whenever a lock is on) and block screenshots (off).

## Data

- Anything deleted in the app is really deleted.
- Money is stored as a whole number of the currency's smallest unit. Half of one rounds up.
- Records have random IDs. A delete erases the record. Only while a paired device still has it, a marker with just its ID stays.

## Home

- One month at a time, starting at this one. Arrows or a sideways swipe move between months, back to the first month with an expense. A swipe that starts on an expense works on the expense, unless both of its swipes are off.
- A past month shows what was spent and how a monthly budget ended. A weekly or custom budget shows in the current month only.
- The big figure is what was spent this month, with or without a budget.
- The chosen budget sits under it as a card: a ring of how much of it is spent, and what is left or over. A tank and day bars are other looks, picked in Settings. Nothing compares spending with an even pace, and no per-day figure is given. In the day bars, days still to come are faint stubs.
- With no budget, the card is a prompt to create one.
- "Due now": subscription charges waiting, each with Mark paid and Skip. A tap edits the subscription.
- The month's expenses grouped by day.
- Below the big figure, Home is made of blocks: Budget card, Due now, Coming up, By category, All budgets and Expenses. The pencil at the top, or Arrange Home under Appearance, lists them to drag, hide and show. It starts with the budget card, Due now and the expenses.
- Coming up: the next two subscription charges, this month only. A tap edits the subscription.
- By category: the four categories that took the most.
- All budgets: each running budget and what is left of it. A tap edits it.
- With the expenses hidden, "See all expenses" opens the month's on their own screen.
- The magnifier at the top of the current month searches every expense, by its name or its category.
- A tap on a row under By category lists that month's expenses in it.
- Over budget, the day bars turn red.
- Tapping the budget card opens that budget.
- In the day bars look, today's date sits under today's bar.
- Over budget, the tank turns red, with a little red liquid left in it. The accent widget turns red too.

## Adding an expense

- A sheet that drags down to close.
- The keypad is a calculator with `+`, `−` and `%`, evaluated left to right. A percentage applies to the total so far, so `50 + 3%` is `51.50`.
- A category is optional. It is picked from a sideways-scrolling row of cards, icon above name, with a card for a new one. A new expense or subscription starts with none, and a tap on the picked card unpicks it. One without is "Uncategorized": a built-in category that stays out of every list and picker.
- A name and a logo are optional.
- It is dated today unless another day, today or earlier, is picked.
- The currency is shekel, dollar, euro or, under More, any other. That list can be searched, and has the chosen and the recently used ones on top.
- Amounts show commas between thousands as they are typed. Holding delete clears the amount.
- Editing an expense opens the same sheet filled in. Everything in it can be changed.
- The amount, the keypad and the sheet's button stay in place while the options between them scroll. Budget and subscription sheets do the same. Where large text or a very short screen leaves no room for that, more of the sheet scrolls, the keys are shorter and the categories come above the name.

## Exchange rates

- From [Frankfurter](https://frankfurter.dev), free and with no account. It is asked only for currencies and a date, never amounts or names.
- An expense in another currency keeps the home amount of its own day.
- Offline, the last rate the app got is used, and the day's own replaces it once there is a connection.
- The home amount can be corrected, for example to match a bank statement.
- What has never had a rate is left out of the totals on Home and Subs, and a line under them says how many.

## Budgets

- Periods: week, month, or custom (start and end dates, optionally repeating).
- A budget counts all spending unless it is limited to some categories. A deleted category drops out of it, and with none left it counts everything. Deleting one says so first.
- Tapping a budget edits it. Unless changed (see Gestures), swiping it right shows it on Home, and the edit sheet can do the same, as can the sheet for a new one once there is another.
- Carry-over is a switch on each budget, off to start with. What is left, or overspent, moves to the next period, counted from when it was switched on. A one-off budget has nowhere to carry to.
- "Preserve budget limit history", a setting that starts on: a finished period keeps the amount it had. Switched off, older amounts are deleted, and past periods and carry-over use the current amount.
- Changing how often a budget comes round starts its history and carry-over again.
- A one-off budget that has ended stays listed as finished until it is deleted, and gives up its place on Home.

## Subscriptions

- A subscription has a price, a currency, a category, an optional name and logo, a next charge, and a cycle: weekly, monthly, yearly, or every so many weeks or months. A charge on the 31st falls on the last day of shorter months.
- A charge becomes an expense when marked paid, or when it is added with a date before today. Mark paid also works before the due date. Skip drops that one charge. Missed charges come up one at a time, oldest first.
- The date is picked as an expense's is, up to 5 years back. A new date before today marks every charge from it up to today as paid, each an expense on its own day, and the next charge is the first on or after today. The sheet says how many before saving, and Undo takes them back.
- The expense is dated the due date, or today when paid early, and remembers which subscription it came from. Deleting a subscription keeps its expenses and forgets the link.
- A charge that has an expense already, as after moving the dates back, keeps that expense as it is: marking it paid only moves to the next date, and says so.
- Tapping one edits it. Unless changed (see Gestures), swiping left deletes it and swiping right pauses or resumes it.
- The tab is a timeline: the monthly or yearly total, a bar of paid against still to pay, a six-month comparison, then charges by date (due now, next 7 days, later this month, next month, paused).
- The comparison covers subscription spending only. It starts at the first month the app was used. Tapping a month compares this month with it.

### Reminders

- A notification, chosen per subscription and off to start with. It goes out a set number of days before the charge (1 to 30), and again on the due day if still unpaid. It shows the name and amount.
- Where the phone blocks Qashy's notifications the sheet says so, and a tap opens the phone's settings for them.
- "Repeat Alert" sends it again in between: daily, every 2 or 3 days, or weekly, offering only what is shorter than the number of days. Repeats stop on the due day.
- A charge left unpaid doesn't hold back the next one's reminders.
- Sent at about 9:00.
- Each reminder goes out once. One held back because notifications were off goes out if they are allowed again that day.
- With Password lock, "Reminders while locked" (on to start with) keeps a copy of what reminders need outside the password: the name, price and dates of each subscription that has one. The copy is encrypted with a key that stays in the phone's security hardware and is left out of backups. Switched off, the copy is deleted and there are no reminders while Password lock is on. Each subscription keeps its reminder setting.
- First setup and Settings say this where the lock is chosen.

## Widgets

- Two widgets: the budget Home shows, with an add button, and upcoming subscriptions.
- Long-pressing a widget opens its own choices. A budget widget shows a ring, a bar, a tank or day bars, on a plain card or one filled with the accent. A new one follows the budget look picked for Home.
- "Sync with settings" is on to start with: the widget looks like the app. Off, it has its own style (Flat or Glass), opacity, and accent and card colors, which it keeps for the next time.
- They go on the home screen, and on the lock screen of phones that allow it.
- They show what was spent. The bar and ring fill with how much of the budget that is, with no pace mark.
- The budget widget opens Home, its add button a new expense, and the subscriptions widget Subs.
- Synced, they use the app's theme, accent, style and fonts (see Glass).
- Where a widget is too small, or the text too large, for everything, a line or a word is left out. Nothing overlaps or shrinks past reading. The subscriptions widget then writes a date short, or marks a late charge red.
- Without Password lock they show amounts, with or without the biometric lock.
- With Password lock, "Widgets while locked" (off to start with) keeps a copy of what widgets show outside the password: the budget's amounts and totals per day, and the next charges with their name, price, date and logo. The copy is encrypted with a key that stays in the phone's security hardware and is left out of backups. Anyone holding the phone can then read those amounts on the widgets. Switched off, the copy is deleted and widgets only say that Qashy is locked.
- They are redrawn when what they show changes and shortly after midnight. Nothing runs in between.

## Backup and export

Settings, under Your data.

- **Backup**: everything except the lock's settings, in the open format in [`backup-format.md`](backup-format.md), so another platform could read it. "Protect with a password" starts on. The password is its own, at least 8 characters, typed twice, and the file uses the same encryption as Password lock (Argon2id and AES-256). Off, the sheet says that anyone with the file can read your spending. A forgotten password can't be recovered.
- **Spreadsheet**: the expenses as CSV. It isn't protected and can't be restored.
- The file is saved where you pick. Nothing exports on its own, and Qashy asks for no storage permission.
- **Restore** replaces everything on the phone with what the backup holds, after showing both side by side. It can't be undone.
- A restore happens whole or not at all. One cut off finishes before anything is shown.
- A file with values no real use would produce is refused whole. The limits are in [`backup-format.md`](backup-format.md).
- Importing from other apps is not part of this design.

## Sync

- Optional, between the owner's devices on the same Wi-Fi. No relay, account or server. Bluetooth is left for later.
- Every connection is post-quantum. Android 17 does that itself; Android 13 to 16 do it with Conscrypt, the engine Android is built on, carried by the app. A connection that can't is refused.
- Devices form one group, of any size. Joining through any member joins them all, and any member can remove another, after being asked a second time. A removed device keeps its copy and stops syncing.
- Pairing: both screens show the same six digits, to be compared.
- Starting a group between two devices that both hold records asks which to keep. The other is replaced, after offering a backup.
- That question comes up only while a group is being formed. From then on the group's records are the correct ones: a device that joins takes them, after a warning and a backup offer.
- A device that joins gets the full history and the pictures added to it, then only changes.
- The latest change wins, for the record as a whole. A delete beats an edit. Changes are ordered by UTC time, with a counter for when a clock is behind.
- Restoring a backup in a group reaches every device, so what was added since the backup is deleted on all of them, also on one that was away and syncs later. It says so clearly first. What is added after the restore stays.
- A phone filled from a backup of a whole other phone has that phone's records and not its key. It leaves the group and asks to be paired again.
- Settings that change the numbers are shared: the home currency and "Preserve budget limit history". The look, the budget on Home and the lock stay on each device.
- While Qashy is open, a change goes out a moment after it is made. Closed, it checks about every 30 minutes, which is on once paired and catches up when another device is open or has Instant sync on. "Instant sync", off to start with, stays ready under a permanent notification.
- A device with Password lock syncs only while unlocked, and the notification says so while it is locked. A device on Standard holds the same records with less protection.
- Not hidden: someone on the same Wi-Fi can tell a phone in a group is there, and know it again by its public key. They get no records and can't pose as it.

## Categories

- Six to start with: Food, Transport, Home, Fun, Health, Other.
- Add, rename and delete, each with its own icon, brand logo or image.
- Deleting a category moves its expenses to one you pick.

## Gestures

- Out of the box, swipe left to delete, and swipe right on an expense to edit it, on a budget to show it on Home, or on a subscription to pause or resume it.
- Under Appearance, each of the three lists sets its own left and right: Delete, Edit, Duplicate or Off, and on budgets Show on Home, on subscriptions Pause.
- A subscription's edit sheet has Pause or Resume above Delete, as a charge that is due has no swipe.
- Each way is one row that shows its choice and opens the list of choices.
- Resuming a paused subscription skips the charges from before today, paid or not: the next one is today's or later. Undo brings them back.
- Duplicate adds an expense again at once, dated today and at today's rate, with Undo. On a budget or subscription it opens a new one filled in the same, to adjust before saving. A span or charge already past starts today. A copy of a paused subscription is not paused.
- A delete happens at once, and Undo, which shows for seven seconds, adds it back.
- The edit sheet of an expense, budget or subscription has a Delete button, so deleting never depends on a swipe.
- Tapping a row edits it.

## Opening

- Settings picks the tab Qashy opens on: Home (default), Budget or Subs. Back from another tab goes to that one first, then closes Qashy. A widget or notification still opens its own tab.

## Logos

- Bundled in the app. No logo service is contacted.
- Soft tint: a light wash of the brand color behind the mark. Brands without a known color get a plain tile.
- About 4,300 with a color, from [Simple Icons](https://simpleicons.org) (CC0) and SVG Logos by gilbarbara (CC0).
- About 14,600 plain ones, mostly Arcticons line icons (CC BY-SA 4.0), with gaps filled from Font Awesome Brands (CC BY 4.0), CoreUI Brands (CC0) and Boxicons (MIT). Many of these are ordinary apps.
- Counts are by name and approximate. The bundle adds about 7.4 MB.
- Settings ends with the app's version.
- A credits screen in Settings names these licences. The logos remain their owners' trademarks.
- Anything missing can use your own image, kept as a small copy inside the database.

## Not decided

- Settings beyond the tab to open on, theme, accent, budget look, corners, spacing, the bar, its + button and names, saved looks, swipes, limit history, categories, the lock, backups and sync. A month starts on the 1st and vibration has no switch.
- Multiply and divide on the keypad are not part of this design.
