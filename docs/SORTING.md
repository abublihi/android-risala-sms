# How a message is sorted

1. Blocked sender: silent, kept out of the tabs.
2. A sender the user moved: the tab they chose.
3. A saved contact, or a number the user has written to: People.
4. Rules, in Arabic and English: signs of fraud (a link the sender would not use, a demand to pay, a borrowed name), a code next to a code word, signs of an advertisement, bank and delivery wording.
5. What the rules leave open goes to a small model (32 KB, letter groups of 2–4), in `assets/model.bin`.

The answer has a kind and `sure`. Only a rule can set `sure`; the model alone never can. Automatic deletion needs `sure`.

## Codes in a bank's list

«الرمز:305172» is a code also without a space after the colon. Numbers with another name in the same list («بطاقة:», «مبلغ:», «من:») are never taken for it, and a receipt that only warns about codes stays a receipt.

## A number alone

A message that is nothing but a number of 4 to 8 digits is a code, also without a word like «رمز» (4 to 6 digits from a private number). From a contact, or someone the user has answered, it stays in the chat. No word confirms it, so it is never deleted automatically.

## What counts as an advertisement

Only advertisements belong under Ads. When in doubt the message stays in Companies or People, where it is seen.

- Phrases have weights and are matched as whole words («وفر» is not found in «متوفر»). One ordinary word («عرض», «مجانًا», "free") is never enough.
- Words about something that happened to the reader (a payment, an order, an appointment, a balance, a fraud warning) weigh against it.
- Two labelled lines («من:», «المبلغ:», "Card:") make a bank receipt, which is not an advertisement.
- A sender ending in `-AD` is an advertiser, but its receipts and codes are not advertisements.
- A private number must also ask to be answered (a link, a number, «اتصل»).
- The model never puts a message under Ads without such a phrase.

When the rules change, raise `Classifier.RULES`: the app then sorts the messages it already has again, except from senders the user moved.

## Known limits

`app/src/test/resources` holds 365 invented messages in six sets; 295 of them are not advertisements, and none may land in Ads (`CoreTest.onlyAdsAreUnderAds`). `messages6` was written after the rules, to measure them: before the last correction 1 of its 62 was wrong, with the old rules 9. Some advertisements are missed and stay in Companies.

The rules were also tried on public collections of real texts in English (not kept here): none of 4,827 personal messages went to Ads. Of real messages in Arabic only one has been checked, a loan instalment reported from a phone (`CoreTest.bankNoticesAreNotAds`).

## Changing it

Edit the rules in `Classifier.kt`, or the patterns in `tools/train.py` and run it, then run the unit tests. `CoreTest.sorting` fails if anything important could be deleted.

The All tab shows every kind but blocked. Companies are grouped by `Company.kt`: first by the sender's name, then by what its last 20 messages talk about; the rest go under Others.
