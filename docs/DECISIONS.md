# Decisions

- **Flat list with pictures of contacts** for the main page. The first version (cards) was dropped.
- **Ads are a tab**, not a second app.
- **No moon or night background** anywhere in this app.
- **Private chats are an extra**, off by default and explained in the guide: most people do not need them.
- **Automatic deletion is off until the user turns it on**, in the first run or in Settings, and covers only what arrives after that moment. Old ones are handled by the clean-up list, where the user sees them first.
- **Rules first, model second.** Rules can be explained and checked; the model only fills gaps, and stays small so it is never felt.
- **App lock and hiding from screenshots are off by default.** The lock screen shows the sender's name without the text.
- **Private chats use a key that the phone opens only after a fingerprint or PIN.** New messages can still be locked away while it is closed, because locking uses the public half.
- **Own index beside the phone's message store.** The store has no fast search or sorting by kind. The store stays the truth, so other messages apps still see everything except private chats.
- **Pages move between one and two columns as they are** (`movableContentOf` in `App.kt`). Rebuilding them lost unsent text and searches each time a foldable was opened.
- **Standing like a laptop, an open chat takes the whole width**: messages above the fold, writing below it.
- **Suspicious messages are never deleted by themselves**, because the warning can be wrong. Blocked senders' messages also stay until the user deletes them.
- **A phone without a screen lock opens the app even when the app lock is on**, so that removing the PIN does not shut the messages away.
- **Pictures of a private chat are locked files** (`files/vault`), and new ones go there without touching the phone's shared store. Nothing leaves the private chats before the shared store has it, and nothing is deleted from the shared store before it is locked away.
- **Group picture messages are not grouped yet**: they show under the person who sent them. Backups hold texts only.
- **A message is known by its number and its date.** Android gives the number of a deleted message to a later one, so the number alone once put new messages under another person.
