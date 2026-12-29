# Backup format

What Export writes and Restore reads, the same for any platform. Version 1.

## The file

Without a password the file is the JSON below, in UTF-8, saved as `qashy-backup-<date>.json`. With one it is saved as `qashy-backup-<date>.qashy`, and is this, in order:

| Bytes | What |
| --- | --- |
| 8 | `QASHYBK1` in ASCII |
| 4 | Argon2id memory in KiB, a big-endian integer |
| 4 | Argon2id passes, the same |
| 4 | Argon2id lanes, the same |
| 16 | Salt, new for each file |
| 12 | AES-GCM nonce, new for each file |
| rest | The JSON encrypted with AES-256-GCM, ending in its 16-byte tag |

The first 48 bytes go into the encryption as additional data, so a changed byte anywhere stops the file from opening.

The key is 32 bytes of Argon2id (version 1.3) over the password and the salt. The password is put in Unicode form NFC and then encoded as UTF-8. Qashy writes 64 MiB, 3 passes and 4 lanes. It reads from 8 to 256 MiB, 1 to 16 passes and 1 to 16 lanes.

## The JSON

| Key | Value |
| --- | --- |
| `format` | `"qashy-backup"` |
| `version` | `1`. A reader refuses a higher one. |
| `createdAt` | When it was saved |
| `settings` | An object |
| `categories`, `expenses`, `budgets`, `subscriptions`, `images` | Arrays of objects |

A reader takes all of a file or none of it: a missing or repeated key, a value of the wrong type or outside its limits, or an expense or subscription whose category isn't there rejects the whole file. Two kinds of dangling reference are let go of: an expense's `subscriptionId` that names no subscription reads as `""`, and a budget drops a category that isn't there.

The limits, far past any real use:

| What | Limit |
| --- | --- |
| The file | 64 MiB |
| An amount | 1,000,000,000,000,000 of the smallest unit |
| A day | 1900-01-01 to 2200-12-31 |
| A rate | Above zero, at most 40 digits, with an exponent no further out than 10^20 up or 10^-40 down |
| `every` | 1 to 1,200 |
| `settled` | 0 to 100,000 |
| `remindDays` | 0 to 365 |
| `repeatDays` | 1 to 365 |
| A `custom` budget | `lastDay` from `firstDay` to 36,599 days after it |
| An image | 2 MiB |

Throughout:

- A **time** (`createdAt`, `updatedAt`) is a whole number of milliseconds since 1970-01-01 UTC.
- A **day** is `"YYYY-MM-DD"`, with no time zone.
- A **currency** is an ISO 4217 code.
- An **amount** (a key ending in `Minor`) is a whole number, zero or more, in the currency's smallest unit: agorot for ILS, yen for JPY.
- An **id** is a string, unique in its array.
- A **logo** is `"icon:<name>"` (a category icon), `"logo:<key>"` (the bundled library) or `"image:<id>"` (one of `images`).
- A key marked "optional" is left out when it has no value.

### settings

| Key | Value |
| --- | --- |
| `currency` | The home currency, which totals are in |
| `theme` | `"Light"`, `"Dark"` or `"System"` (same as phone) |
| `accent` | `"Blue"`, `"Marigold"`, `"Jade"`, `"Orchid"`, `"Aqua"`, `"Lime"`, `"Tangerine"`, `"Rose"`, `"Sand"` or `"Wallpaper"` (Material You) |
| `customAccent` | Optional: an accent picked by hand, as `"#RRGGBB"`, which is used in place of `accent`. A file without it, or with another shape of value, has none. |
| `customBackground` | Optional: the color the app's surfaces are tinted with, as `"#RRGGBB"`. A file without it has none. |
| `budgetLook` | `"Ring"`, `"Tank"` or `"Days"` |
| `homeBudget` | Optional: the id of the budget Home shows |
| `preserveHistory` | Whether past periods keep the amount a budget had then |
| `startTab` | Optional: the tab Qashy opens on, `"Home"`, `"Budget"` or `"Subs"`. A file without it, or with an unknown value, leaves the device's own. |
| `savedLooks` | Optional: the looks saved under Appearance, each with `id`, `name`, `theme`, `accent`, `budgetLook`, `corners`, `spacing`, `bar`, `plus`, `names`, `style`, `clarity`, `bend` (`"Low"`, `"Medium"` or `"High"`), `ground` (`"Water"`, `"Night"` or `"OneLight"`), `letters` (`"AtOnce"` or `"Follow"`), `edges` (`"Bright"`, `"Soft"` or `"Faint"`) and, when it has them, `customAccent` and `customBackground`, in the values given here. A look without an id or a name is passed over, as is one whose id came before, and a name is cut to 24 characters. A value that is missing or unknown is the default: `"Dark"`, `"Blue"`, `"Ring"`, `"Round"`, `"Roomy"`, `"Dock"`, `"Corner"`, `true`, `"Flat"`, `"Clear"`, `"Medium"`, `"Water"`, `"AtOnce"` and `"Soft"`, with no custom colors. A file without `savedLooks`, or where it is not an array, leaves the device's looks as they are. |
| `look` | Optional: an object holding `corners` (`"Round"`, `"Soft"` or `"Sharp"`), `spacing` (`"Roomy"` or `"Compact"`), `bar` (`"Dock"` or `"Pill"`), `plus` (`"Corner"`, `"Beside"` or `"Middle"`), `names` (`true` or `false`) and the swipes `expenseLeft`, `expenseRight`, `budgetLeft`, `budgetRight`, `subLeft` and `subRight` (`"Delete"`, `"Edit"`, `"Duplicate"`, `"Off"`, or for budgets and subscriptions `"Own"`: show on Home, or pause). `homeOrder` lists Home's blocks in order and `homeHidden` those put away, each as `"Budget"`, `"Due"`, `"Upcoming"`, `"Categories"`, `"Budgets"` or `"Expenses"`. `style` is `"Flat"` or `"Glass"`, and `clarity` and `bend`, which only glass uses, `"Clear"` or `"Tinted"` and `"Low"`, `"Medium"` or `"High"`. `ground` is what lies behind dark glass: `"Water"`, `"Night"` or `"OneLight"`. Also for glass, `letters` says whether letters and icons change color all at once (`"AtOnce"`) or only where the glass is (`"Follow"`), and `edges` how bright its edges are: `"Bright"`, `"Soft"` or `"Faint"`. A value that is missing or unknown, or a file without `look`, leaves the device's choice as it is. |

Settings about the lock, and those that only mean something on one device, are not in a backup.

### categories

`id`, `name`, `logo`, `position` (order in lists, lowest first), `createdAt`, `updatedAt`.

The category with the id `uncategorized` stands for having none. It is in the file when something uses it, is not counted or listed as a category, and its `logo` is `"icon:none"`.

### expenses

| Key | Value |
| --- | --- |
| `id`, `createdAt`, `updatedAt` | |
| `categoryId` | One of `categories` |
| `name` | May be empty: the category's name shows |
| `logo` | Optional: the category's shows without it |
| `amountMinor` | In the home currency, as of the day it was spent |
| `currency`, `originalMinor` | What it was paid in, and how much |
| `rate` | Optional: home units for one unit of `currency`, as a decimal string |
| `ratePending` | True while `amountMinor` is a stand-in until that day's rate is known |
| `day` | The day it was spent |
| `subscriptionId` | Optional: the subscription it paid, or `""` once that one is deleted |

### budgets

| Key | Value |
| --- | --- |
| `id`, `createdAt`, `updatedAt` | |
| `name` | May be empty |
| `amountMinor` | In the home currency |
| `period` | `"week"`, `"month"` or `"custom"` |
| `firstDay`, `lastDay` | For `custom`, its first and last day |
| `repeats` | A custom period that starts again, the same length, when it ends |
| `carryFrom` | Optional: the day carry-over was switched on |
| `categories` | The ids it counts. Empty counts all spending. |
| `pastAmounts` | `{ "until": day, "amountMinor": amount }`: what the amount was until the day it changed |

### subscriptions

| Key | Value |
| --- | --- |
| `id`, `createdAt`, `updatedAt` | |
| `categoryId` | One of `categories` |
| `name` | May be empty: the category's name shows |
| `logo` | Optional |
| `currency`, `priceMinor` | What one charge costs |
| `unit`, `every` | A charge every `every` weeks (`"week"`) or months (`"month"`). A year is 12 months. |
| `anchorDay` | A day it fell due. Charges are counted from it, so one on the 31st falls on the last day of a shorter month and returns to the 31st. |
| `settled` | How many charges from the anchor are paid or skipped |
| `paused` | |
| `remindDays` | Optional: days before a charge to remind |
| `repeatDays` | Optional: days between repeated reminders until the due day |

### images

`id` (what follows `image:` in the logos that show it) and `data`, the picture in base64.

## The spreadsheet

The other export is the expenses alone, as CSV, oldest first: `Date`, `Name`, `Category`, `Amount`, `Currency`, `Original amount`, `Original currency`, `Rate`. It is UTF-8 with a byte order mark and CRLF line ends. `Amount` is empty while an expense still waits for its first exchange rate. A name that a spreadsheet could read as a formula gets a leading `'`. It can't be restored.
