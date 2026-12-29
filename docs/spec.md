# BlueLiner Kit: build spec for version 0.1

Design agreed by Dave on 21 Dec 2026 from the clickable mock-up and the proposal (see the project's
Kit proposal, "Features from rival apps" and "Why it works" sections). Free with donations.
Tabs: Trips, Lists, Kit. Play title: "BlueLiner Kit: Packing Lists".

## In 0.1

| Area | What it does |
| --- | --- |
| Always list | Generic things that go into every trip by themselves; go items checked again at the door |
| Plan a trip | Name, leave date and time, stops with nights, who's going (each person gets their own items; Dog and Shared once), activities, conditions (Wet, Cold, Hot, Driving, Dog, Abroad, Flying), washing day, saved lists; forecast link opens the Met Office (Kit stays offline) |
| Packing | List, Bag, Room and Person views; per-night quantities with the reason shown; bag weights against limits; GO and NEW tags; cues; carry on from where you stopped; undo on every tick; add to this trip only; per-line options (bag, who, rename, remove, not for me); share or print as text |
| To buy first | Items with who they're for and a by-date; ticking moves them into the packing list |
| Before you go | Jobs at the right time before leaving (abroad, dog, driving, flying rules with sources), night-before and morning jobs, sweep per stop, return check; notifications with Done; still-to-pack nudge 2 days before |
| Door check | Go items then house checks worded as end states; tick at the end or one at a time (look, point, say); every tick keeps its time; never blocks leaving |
| Away and home | Leave-behind sweep per stop; return check with "lost or left" and where it was last ticked |
| Review and lists that learn | Didn't use / used it, wished I had; suggestions (make optional, drop, add) only on yes; Keep as is; Not for me, never suggest again; versions with undo |
| Lists | Packing lists, building blocks, condition and activity blocks (editable rules), repeat checklists with auto-reset; edit in place, move up or down, duplicate, rename, delete with undo, autocomplete from your own kit |
| Paste a list in | Text or shared text to items with quantities and guessed groups; CSV and LighterPack import |
| Kit tab | Everything you own once; change it and every list updates |
| Backup | Daily backup to a chosen folder (last 7 kept), save and restore, CSV export |
| Feedback, donations, app lock | As in every BlueLiner app |

## In 0.1.2: home emergency supplies (agreed by Dave, 22 Dec 2026)
- Ready-made checklist "Home emergency supplies" with a choice of 3 days, 7 days or 3 weeks, and how many people, babies and pets.
- Groups: water; food that needs no fridge or cooking; light and warmth; radio and power; cash, documents and phone numbers; first aid and medicines; hygiene; baby; pets (baby and pet groups only when needed).
- Drinking water 3 litres per person per day (9, 21 or 63 litres each), plus 1 litre each a day for cooking and washing.
- Only used-up things grow with the length; torch, blankets and so on stay the same. Stepping up keeps ticks, renames and added items; ready-made lines taken off stay off. Ticks never reset by themselves.
- Wording: only the 3-day list is credited to the UK government's Be Ready advice. 7 days and 3 weeks are labelled as BlueLiner Kit's own amounts, and the app says it is not connected to the government.
- Existing installs get an "Add: Home emergency supplies" row in Lists.
- 0.1.3: checked line by line against the Be Ready checklist PDF Dave supplied (22 Dec). Wording now follows it (cash as coins, notes and cards; FM radio; ready-to-feed formula; hygiene and bathroom products; phone numbers with medication and doses). Lines not on the checklist (tin opener, cables, painkillers, bin bags, pet lead/carrier) carry a "Kit's extra" tag. Lists made with the old wording pick up the new names unless the user renamed them.
- Later (v1.1): expiry dates and a six-monthly check reminder.

## In 0.1.4: feature tips trial (Dave chose 26 Dec 2026 to try them in Kit first)
- Trial rules M16 to M21 of the Feature discovery guide (https://claude.ai/artifact/GeZ9iBDjbYY85NfoQTMFCZ).
- Three tips, each beside its control after a clear sign: three things typed in a row on a list (Paste a list in); a second door check finished with Confirm at the end (One at a time, shown after the check is done); a packing list using two or more bags, before anything is packed (Pack by bag).
- Limits: one tip a day; each tip shown on two days at most; never again once used or closed (Not now closes it); never mid-job; never on the same visit as the donation card.
- Menu > "What this app can do": every feature in one line named by its result, Try it, a tick once used, closed tips noted. No percentage, badge or reminder.
- Settings > "Show tips" switch. Everything about tips is kept on the phone only.

## Planned for a coming build: still-to-pack on the lock screen (agreed by Dave, 28 Dec 2026)
Idea from a South Korean packing app (rated 4.6 from 3,810 ratings), via the overseas apps research. See what's still to pack without opening Kit.
- **Started by you, from the Pack screen:** a "Show on lock screen" switch. It's off until you turn it on, and you can stop it from the notification.
- **Android 8 to 15:** one quiet, ongoing notification: "12 of 47 left to pack · Lakes at Christmas", with the next group still to pack, plus Open and Stop. It updates on every tick, and on Android 13+ it uses the notification permission Kit already asks for. It ends when everything is packed, when the door check is done, or the day after you leave. On Android 14+ you can swipe it away (Android allows that for ongoing notifications), and it stays gone for that trip.
- **Android 16:** the same notification asks to be shown as a Live Update. That puts it at the top of the lock screen with a packed/left progress bar, plus a "12 left" chip in the status bar. It fits Google's rules: you start it, it's in progress, and it's time-limited. It needs the POST_PROMOTED_NOTIFICATIONS permission, standard or ProgressStyle, ongoing, no custom layout and no colour fill. If the phone or the user turns Live Updates off, it shows as the normal notification.
- **Privacy:** the lock screen shows only the counts and the trip name. Item names show only after unlocking, unless you choose "Show item names on the lock screen" (off by default), because anyone can read a lock screen.
- **Later, with the home screen widget:** Pixel phones on Android 16 QPR2 or later can put any app widget on the lock screen, so Kit's planned widget would work there too.
- **To test:** Android 8.0, 10, 12, 13, 14, 15 and 16 emulators (posting, updating, ending, swipe-away on 14+, and promotion on 16). Samsung's lock screen can't be checked on emulators, so it needs a real phone.
- Sources: [Live update notifications](https://developer.android.com/develop/ui/views/notifications/live-update), [Lock screen widgets on Pixel phones, Android 16 QPR2](https://www.androidauthority.com/android-16-qpr2-lock-screen-widgets-pixel-phones-how-use-3621781/).

## Planned for the next build: everything moves to a new phone (design guide rule K14, Dave 28 Dec 2026)
- Backup and the new-phone move carry every list, trip and setting, app lock included. If the new phone has no screen lock, Kit says so and asks.
- Turn Android's phone-to-phone copy back on for Kit's data.
- Old backup files must still open.
- Method, file layout and tests: /mnt/project-files/design/personalisation/move-to-a-new-phone.md. Check it before building, because the file format may change after the iPhone trial.

## Planned for the next build: personalisation review (28 Dec 2026, design/personalisation in project files)
- Done in the review fixes: a half-planned trip is kept as a draft (Settings.planDraft).
- To do: "Who's going" starts from the last trip and offers names used before.
- To do: settings go in the backup (see "everything moves to a new phone" above).
- To do: a new trip starts from the last leaving time.
- To do: times follow the phone's 12 or 24 hour clock.

## Planned for the next build: design guide changes (agreed by Dave, 29 Dec 2026)
Report: https://claude.ai/artifact/R9S3nBJqocip3FCEiTDe8W
- The donation card and menu row become "Support BlueLiner", and follow rule S26 on when it may ask.
- Tips close with "Got it" instead of "Not now" (S13). Check the guide first: this may wait until Dave has tried the 0.1.4 tips.
- In dark theme, outlined buttons and selected chips get a buff edge instead of navy (S18, S19).
- New intro wording for More from BlueLiner (S17).
- Tabs, Back and keep my place now follow rules V12 to V14.
- Still open with Dave: whether delete asks first or offers Undo. Read T6 and S11 in the guide when building.

## Idea, not agreed: say what's in each bag (Dave, 28 Dec 2026, from the home finder idea)
- While packing, pick a bag and say what's going in it ("toiletries, two jumpers, phone charger"). Kit shows the list so you can check it and fix anything it misheard, then keeps it as that bag's contents.
- Fits what Kit already has: every line already has a bag, the Pack screen has a By bag view, and bags have weight limits. Spoken text could go through the same reader as Paste a list in (Paste.parse), with each item matched to a line already on the trip, or added as a new one.
- Voice: Android's on-device speech recogniser (Android 12 and later), so it stays offline. On older phones, the keyboard's microphone button works in the same text box.
- The home finder thread covers rooms and moving boxes.

## Second review fixes (28 Dec 2026, not yet in a test build)
Found by reading every file of 0.1.4. Core tests 51 of 51 pass. The 16 screen tests pass on a simulated Android 15 on the build machine; and the first review commit passed all 16 on emulators for Android 8.0, 10, 12, 13, 14, 15 and 16 (GitHub run 52340050176).
- **Undo could wipe later work.** The Undo message stayed on screen until tapped, and tapping it put the whole of Kit back to how it was when the message appeared, losing anything done since. It now goes after about 10 seconds, and Undo is refused if anything else has changed. The restore Undo still stays until closed.
- **Restoring the wrong file emptied Kit.** Any file holding `{}` (another app's backup, say) read as "0 lists and 0 trips". Files that aren't Kit backups are now refused. Old Kit backups still open.
- **Unreadable data was overwritten.** If neither saved copy could be read, Kit started again and the next save wrote over the old file. The file is now kept to one side, and Home says what happened. Saves are also flushed to storage before they replace the good copy.
- **Changing a trip lost hand changes.** A renamed or moved line lost its tick, a changed quantity or bag went back, and a thing taken off the trip came back. All are now kept (new fields `Line.src`, `Line.mine`, `Trip.removed`, each with a default, so old data reads as before).
- **A half-planned trip was lost** on Back, or if Android closed Kit while the forecast was open. It is now saved as it is typed; Home shows "Carry on planning" and the form has "Start again".
- **Home hid the next trip** behind one that was over and not reviewed, for up to two weeks. The next trip now has the card, and the finished one gets a "Home from ..." row.
- **The keyboard could cover the box being typed in** (edge-to-edge windows aren't resized for it). The screen now sits above the keyboard. To be confirmed on the emulators.
- **Move up / Move down** often did nothing you could see on packing lists, because items are shown by group. It now swaps with the neighbour in the same group.
- **Pasted sizes read as counts:** "3 season sleeping bag" became 3 of "Season sleeping bag". Sizes such as season, man, L, ml and pin now stay in the name.
- **Google Play donations library moved from 7.1.1 to 9.2.1.** Google Play has refused new apps and updates on version 7 since 31 Aug 2026 ([support timeline](https://developer.android.com/google/play/billing/deprecation-faq)); version 9 is accepted until 31 Aug 2028, and it matches Scan. Buying a donation is not tested (it needs a Play listing).
- Picking a huge file to restore or import can no longer freeze the app (20 MB limit), and a backup folder that refuses lasting permission shows a message.

Still open after the review (not changed): see the review report, https://claude.ai/artifact/NXUuRiC5KH9QZxiiF6LDoz ("Found but not changed").

## Not in 0.1 yet (planned)

- Door check when the phone joins the car's Bluetooth (v1, off by default): next test build.
- Item photos, and a photo on the door check: next test build.
- Drag to reorder (0.1 has Move up / Move down).
- Version 1.1: serial numbers and photos, loans, expiry dates.
