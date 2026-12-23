# Principles

1. **No internet.** The app has no `INTERNET` permission. CI fails if a library brings it in.
2. **Never lose a message.** Automatic deletion touches only codes and ads that arrived after the app was installed, that a clear rule recognised, that are not starred, and whose time has passed (and messages from senders the user blocked, after 30 days). A wrong guess may put a message in the wrong tab; it may not delete it.
3. **People come first.** A saved contact, or a number the user has answered, is never sorted away.
4. **The user's choice wins.** Moving a sender to another tab is remembered for that sender.
5. **Fast.** Sorting one message takes well under a millisecond, lists are paged, and counts are kept ready (`conv` table) instead of computed while scrolling.
6. **Honest words.** Private chats protect what is stored on the phone. Text messages themselves cross the carrier's network unencrypted, and the app says so.
7. **One design with Ahilla.** Same colours, type, tab pill, round add button and editor page.
