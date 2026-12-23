# AGENTS.md

Instructions for anyone working in this repository with an automated tool.

## Rules about authorship (must follow)

- Never add yourself as a co-author. Do not write `Co-Authored-By`, `Generated with`, `Created by`, or any similar line in commit messages, pull request descriptions, code comments, or documentation.
- Never mention an AI tool, assistant, or agent anywhere in the repository: not in the app's text, the README, comments, commit messages, or release notes.
- Commit as the repository owner (`abublihi`). Commit messages are one short line describing the change, in plain English.
- Never commit keystores, signing keys, passwords, tokens, or any other secret. Never commit real messages, names or phone numbers: test data is invented.

## Project

Risala (رسالة) is an Android messages app. Package `com.risala.app`. Kotlin, Compose (Material 3), Room, Paging. `minSdk` 26, `targetSdk` 34. No Gradle wrapper; CI uses Gradle 8.9.

| Folder | What it holds |
|---|---|
| `core/` | No Android code: sorting (`Classifier.kt`, `TextModel.kt`), Arabic text rules for search (`Norm.kt`), dates (`Dates.kt`), picture messages (`Pdu.kt`) |
| `data/` | Room index, settings, contacts, private chats, backup. `Store.kt` is the only place that changes messages |
| `sms/` | Sending, receiving, notifications, daily cleaning |
| `ui/` | `Theme.kt`, `Design.kt` (shared look with Ahilla), `App.kt` (tabs, two panes, fold), then one file per area |
| `tools/train.py` | Makes `assets/model.bin` from invented patterns |

## Read these first

- [docs/PRINCIPLES.md](docs/PRINCIPLES.md): what must stay true.
- [docs/SORTING.md](docs/SORTING.md): how a message is sorted and when it may be deleted.
- [docs/TESTING.md](docs/TESTING.md): the tests and how to read their results.
- [docs/DECISIONS.md](docs/DECISIONS.md): what was chosen or dropped, and why.

## How to work with the owner

- The owner writes in Arabic and tests on a real phone. Reply in Arabic unless they write English. Keep it short: what changed, and what is not yet verified.
- For anything visual, show the design first, then build, then match the design.
- Say plainly when something was not tested on a device.
- After each change: commit, push, wait for CI, and report if it failed.

## Conventions

- Every visible string is written in both languages: `l.t("English", "عربي")`. Numbers go through `l.num(...)`; counts through `l.messages(n)`, `l.codes(n)` and the like. Right-to-left first.
- Few settings, strong defaults.
- Lists of messages are always paged. Nothing reads all messages into memory for a screen.
- Keep the README in step with real features, in both languages.
