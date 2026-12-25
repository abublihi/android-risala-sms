# Tests

**On every push, `build.yml`**: unit tests (`CoreTest`), the APK, and a check that the app has no internet permission.

**`e2e.yml`**: Android emulators, all at the same time. A run is as long as its slowest one, so the long tests have emulators of their own.

| Set | When | What |
|---|---|---|
| `quick` | Every push (not for documents alone) | A small phone, the usual phone and an open foldable |
| `full` | By hand, when a piece of work is finished | 12 screen sizes (small phone, flip cover, foldable closed and open, tablets, both directions) at two font sizes each, and the usual phone on Android 10 and 15 |
| `many` | Every night after a day with changes | A phone with 100,000 messages, on Android 14 and 15 |
| `release` | By hand, before a release | `full` and `many` |

**Before a release `release` must pass.** `quick` alone does not cover tablets, the flip cover, the foldable's cover or other Android versions.

| Test | What it does |
|---|---|
| `Walk` | Opens every screen in Arabic light and English dark, and checks each text for being cut, split or covered |
| `Flows` | A phone with over 20,000 messages: reads, sends, searches, cleans with one message taken out, moves and blocks senders, automatic deletion, scheduling, and private chats with a real screen lock. Each step is checked in the phone's own message store. Also prints speeds |
| `More` | An empty phone, long texts and emoji, a picture message, no network and sending again, a reply from the notification, a waiting message (seen, cancelled, sent once at its time), text handed over by another app, backup and restore, deleting a chat, the app lock |
| `Bare` | The first run saying «no» to every permission, and another app being the main one |
| `Full` | 100,000 messages: how long search, opening chats, clean-up lists and a new message take, then opening, scrolling and memory (`speed.txt`) |
| `Live` | Real text messages sent to the emulator: arrival, sorting, notifications |
| `Folds` | A half-open foldable, as a book and as a laptop, that the open chat and unsent text stay when the screen restarts, and that a half-written message and a search stay when the phone is really opened and closed |

Results are on the `e2e` branch (those of `many` stay with its run): `README.md` has the table, each folder a `report.txt` and the pictures, problems boxed in red.

One screen only: run the workflow by hand with, for example, `["phone"]`.

**Not covered**: a real phone and carrier, picture messages over a real network, two SIM cards, fingerprint hardware (the test uses the PIN).
