# Toolkit native app — Phase 6 to 11

Ek baar me sirf EK phase paste karein. Har message ke ant me yeh line bhi rahe (har phase me likhi hui hai):
"Pehle se chal rahe rules, calculation, saved data aur backup format ko mat badlo. Sabhi purane tests pass hone chahiye."

---

## PHASE 6 — UI ko web app jaisa compact banao
(4 screenshots saath attach karein: 1_events, 2_register, 3_report33, 4_feeders)

The UI is much too big on my phone. Make it match the attached screenshots of the web app (taken on a 360dp wide screen at 2x). Change only the UI, no logic.

Why it is big and must be fixed:
- Ignore the system font size: provide Density with fontScale = 1f for the whole app.
- Do not use OutlinedTextField/TextField inside tables or toolbars (56dp minimum). Use BasicTextField / Text in a plain bordered Box.
- Turn off the 48dp minimum touch size inside tables and toolbars (LocalMinimumInteractiveComponentSize = 0).

Sizes at 360dp width (scale by screenWidthDp/360 on other phones, and by my zoom setting):
- Top bar 32dp: logo 20dp, title "Toolkit" 11sp bold; zoom control, theme and customize buttons 22dp high.
- Bottom navigation 36dp: icon 11dp, label 8sp (Events, Reports, Feeders), thin blue line above the active one.
- Cards: padding 8dp, corner 8dp, 1dp border, gap 8dp. Buttons 26dp high, text 8sp, corner 6dp, side by side and wrapping.
- Table header 26dp, text 8sp bold. Data row 34dp, text 9.5sp, times in monospace. Cell padding 6dp. Borders 1px.
- Events column widths: CB 56dp, Se 73dp, Flag 61dp, Tak 77dp, Type 61dp, Side 55dp, Jack Bus 63dp, Check 140dp. Header row and CB column stay frozen.
- Register: CB column 45dp, each time column 40dp, Flag 62dp, row 25dp, feeder heading row 24dp with a coloured left bar (blue, green, amber, rose, violet, cyan repeating).

Dark colours: background #162138, top bar #0F172A, card/cell/bottom bar #111A2E, border #263552, primary button #1447E6, error row #361722, error CB cell #541D25. Events header colours: CB #1E293B, Se #10324A, Flag #3D2C12, Tak #0F3835, Type #421726; other columns in the same dark style. Keep a matching light theme.

Zoom: 70% to 160%, separate "App" and "Sheet" (table only) targets, saved.

Pehle se chal rahe rules, calculation, saved data aur backup format ko mat badlo. Sabhi purane tests pass hone chahiye.

---

## PHASE 7 — Aasaan "Token Banao" system: screen se chuno (formula nahi)

Add global custom tokens that I create only by tapping. No formulas anywhere. RULE: ANY value shown ANYWHERE in the app can become a token, and a token can be used ANYWHERE text or a value is entered. The examples below are only examples, not the list of allowed sources.

### Screen: Customize > Tokens
My tokens: name, source in plain words (e.g. "Register > Civil Line > Upyogi supply"), TODAY'S LIVE VALUE, edit, delete (warn if used). Button "+ Naya Token" offers two ways: "Screen se chuno" (main) and "List se banao".

### Way 1: Screen se chuno
The app enters pick mode: a top bar "Jis value ko lena hai us par tap karein" with Cancel. I move between all tabs, sub-tabs and dialogs and scroll as usual; every value gets a thin dashed outline. A tap only selects, it never edits or presses anything.
Everything is pickable, for example: every cell, row heading, column header and note of Register; every cell of the 33 kV report; every cell of Events and Feeders; date, mode, Valid and Check-error counts; extra columns, highlight results and every cell of custom tabs; lines of the generated text report; History counts.
IMPORTANT for the code: show every value through ONE shared component that knows its data address (source, column, row identity). Then every screen, column or tab added now or later (Phases 8, 9, 10) is automatically pickable with no extra token code.

After a tap show a sheet: what was picked in words, its current value, the suggested name (editable; letters, digits, _ ; unique) and:
- Kiske liye: "Sirf yahi (is feeder/row ki)" | "Har line ka apna feeder" (only for per-feeder data) | "Sabhi" (each on its own line as "Name: value", or total, or count). Tapping a column header means "Sabhi".
- "Value na mile to": "-" (default) | khali | apna text | poori line hata do.
- Time display, for time values: 0230 | 2.30 | 150 minutes.
Back returns me to where I was.

### What to save
Never save screen position or row number. Save the meaning: source table, column key, and a permanent identity of the row (feeder id with CB as backup; custom tab row id). If a feeder has several register rows ask "pehli value" or "sabhi comma se". Event rows move and get cleared, so if I tap an Events cell ask: "Is feeder ki yeh value" (choose event types; then first, last, all comma se, count or duration). Always recalculate from current data; never store the picked value itself.

### Way 2: List se banao
Same choices by tapping chips: kya chahiye (every column of every table and tab, plus count, duration, timings, own text) > kis feeder ka > kaunse events (TR, BD, TRBD, SD, RO, OP, FR, or all) > kaise dikhe.

### Value na mile to / error handling
- Feeder has no events today: NOT an error. Use the normal value (upyogi 2400, jack bus NIL, totals 0000, actual 24, count 0).
- Cell really empty (e.g. no trip time): use my "Value na mile to" choice.
- Feeder, column or tab deleted: token is BROKEN. Red in the list with the reason and "Dobara chuno". Match by feeder id first, then CB. A renamed feeder or changed CB must keep working.
- Mode E: show "R mode on karein".
- Some event rows have Check errors: compute from valid rows and show "n galat entry chhodi gayi".
- Feeder not in the 33 kV report: use my choice and explain why.
- Two tokens that depend on each other: refuse to save and say which.
Never print an error message inside a report and never turn a missing value into 0 by yourself.
Before Copy, Share, PDF or Excel, if a used token is broken or missing, or event rows have errors, list them with "Theek karo" and "Phir bhi banao". In Excel a broken token leaves that cell unchanged.
Before deleting a feeder, column or tab used by a token, warn me with the token names.

### Meaning of each data type (common types; use the existing engine results, never a new calculation)
- Upyogi supply: the Register "उपयोगी आपूर्ति" of that CB. CB with no register block: "2400" (jack bus: "NIL").
- Actual supply: the 33 kV report value. Feeder not in the 33 kV report: "-".
- Total with RO / without RO: Register totals; no block: "0000".
- Count: number of valid own events of the chosen types. Duration: merged minutes of those events. Timings: "se to tak" of those events in time order, joined ", ".
- Reason, Remarks: from the 33 kV report row ("" if not in the report).
- Upyogi and total formats come from minutes; "NIL" stays "NIL"; 2.30 format uses the same rule as Actual supply.
- Values are computed only from valid rows. In mode E show "R mode on karein" instead of a value.
- "Har line ka apna feeder" means: the feeder of the report row where the token is placed. Where there is no feeder row (header/footer) show "-".

### Tokens har jagah use ho
Every editable text place gets an "Insert token" button that shows the list with live values and inserts {name}: text report header, item line and footer; remarks templates (there Reason/Remarks tokens are not allowed, to avoid loops); PDF titles; custom column values; Excel fill screen, where I can also map "cell address -> token" (for example D7 -> {upyogi_civil_line}), remembered per template and written together with the other cells.
Keep built-in placeholders ({date}, {feederDisplay}, {actualSupply}, {range} etc.) working. Store tokens in backup under customization.studio.customTokens as {id,key,value,description} plus an extra "spec" object {source,column,rowIdentity,scope,types,pick,format,combine,fallback}; a token without "spec" is plain text.

### Tests
Pick Register > Civil Line > Upyogi supply with events 1|0915|oc|1045|TR|D: value 2230. Delete that event: 2400. Change the feeder name or CB: still works. Delete the feeder: token red, not 0.
Second set (default config; events 1|0500|oc|0630|TR|D, 1|0500|ef|0630|BD|D, 1|0600||0800|RO|, 1|0900||0930|OP|, 1|1000||1015|FR|, 1|1400|oc,ef|1500|TR|T, 1|1430||1600|SD|D)
For CB 1: upyogi 1815; actual 18.15; total with RO 0545; without RO 0330; count TR = 2; duration TR (0000 format) = 0230. For CB 5: upyogi 2400; actual 24.

Pehle se chal rahe rules, calculation, saved data aur backup format ko mat badlo. Sabhi purane tests pass hone chahiye.

---

## PHASE 8 — Customize ke baaki features

1. Register headers: rename or hide each section (cb, trip, bd, sd, ro, totalWithRo, totalWithoutRo, usefulSupply); same for 33 kV report columns. Apply to screen and PDF.
2. Custom Register columns: header, group header, scope "per row" or "per feeder" (per feeder shows only on the block's first row), types (list or ALL; empty list matches nothing), operation, format (0000 / 2.30 / 150m):
   - static text: show the text. (A token may be chosen as the value.)
   - count events: number of matching events; per row with none = blank.
   - show flags/reasons: "flag side" of matching events, unique, joined ", ".
   - add durations: per feeder = merged minutes; per row = simple sum; per row with none = blank.
   - subtract from 24h: 1440 - that sum, not below 0; per row with none = blank.
   - subtract types: minutes(types) - minutes(subtract types), not below 0; per row blank only if both lists match nothing.
   "per row" looks at the events in that register row, "per feeder" at all own events of the CB.
3. Remarks editor: custom conditional rules (name, on/off, type, flag, side, CB list, minimum minutes, template) with reorder — first match wins as already implemented — and custom placeholders (key, value).
4. Multiple text report templates: add, copy, delete, choose data source (33 kV report, Register, Events, Feeders), header, item, footer, separator, and a visual "skip row if" condition (field, = / not = / > / < / empty, value).
5. Table layout: per column width (0 = auto), row height, font size, wrap, for Events and Feeders; reset button.
6. "Sample Day" button that fills example events.

Pehle se chal rahe rules, calculation, saved data aur backup format ko mat badlo. Sabhi purane tests pass hone chahiye.

---

## PHASE 9 — Extra columns aur row highlight rules (bina formula)

1. Extra columns for Events, Feeders and 33 kV report. Kinds: text, number, time, dropdown (my options), checkbox (Y/N), calculated. "Calculated" is built by picking: column A, operation (+, -, x, /, time difference, join text), column B or a fixed value or a token. Save values with the data, include them in PDF, history and backup.
2. Highlight rules for Events, Feeders, 33 kV report: conditions built by tapping (field, = / not = / > / < / contains / empty, value; several joined with AND or OR), message, colour (red, amber, green, blue). Events rules also have "count as Check error" (such rows are left out of reports). They run after all built-in validation; several messages are joined with " · ".

Pehle se chal rahe rules, calculation, saved data aur backup format ko mat badlo. Sabhi purane tests pass hone chahiye.

---

## PHASE 10 — Apne naye Tabs

Let me create my own tabs: name, icon, default rows, max rows, whether rows can be added/deleted, columns (same kinds as Phase 9), highlight rules (same builder), and buttons with colour and one action: add row, clear rows, fill a column with a value or token, open text report, open another tab. Tabs appear in the bottom navigation (put extras under "More"). Data saved under customTabData[tabId] and included in history and backup. Tokens can be inserted into cells.

Pehle se chal rahe rules, calculation, saved data aur backup format ko mat badlo. Sabhi purane tests pass hone chahiye.

---

## PHASE 11 — Bache hue chhote features

1. Delete warnings: before deleting a dropdown code, feeder, extra column, tab, rule or text template, list where it is used (event rows, rules, templates, tokens) with "Cancel" and "Phir bhi delete karein".
2. Settings-only backup: export and import only customization as JSON (file or pasted text). Also allow pasting a full backup. Button "Original preset par wapas" with confirmation; it resets settings only, never events, feeders or history.
3. Health check screen ("Errors & Health Inspector"): list broken tokens, rules or templates that refer to a deleted column, tab, feeder or unknown placeholder, and dropdown codes used in events but no longer in the list. Each item has a "Theek karein" button that opens the right place.
4. Remarks editor: live example preview (choose type, flag, side, duration and see the phrase), list of available placeholders, remove and restore placeholders.
5. Table layout: auto height, "Best fit" (auto width), "Sab par lagayein".
6. Excel fill screen: preview table (CB, sheet row, name in template, name in app) and a link to edit remarks wording.
7. Crash safety: if a screen fails or saved settings are corrupt, show a screen with "Reload" and "Sirf settings reset (data safe)".
8. Row limits in Customize: Events default rows (used by Clear Events), Events max rows (1-500, default 150), Feeders max rows (1-100, default 30).
9. App name "Toolkit", launcher icon and a short splash screen from the attached app-icon.png.
10. Android back button: first closes keyboard, dropdown, dialog or pick mode, then goes to Events tab, then exits.
11. Save every change immediately, so nothing is lost if Android kills the app. Opening an old backup with missing settings keys must fill them with defaults.
12. History entries and loading them must also include custom tab data and manually typed extra 33 kV cells.
13. PDF, Excel, text and backup files: offer both "Phone me Save" (system file picker) and "Share".

Pehle se chal rahe rules, calculation, saved data aur backup format ko mat badlo. Sabhi purane tests pass hone chahiye.
