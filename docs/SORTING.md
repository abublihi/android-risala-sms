# How a message is sorted

1. Blocked sender: silent, kept out of the tabs.
2. A sender the user moved: the tab they chose.
3. A saved contact, or a number the user has written to: People.
4. Rules, in Arabic and English: signs of fraud (a link the sender would not use, a demand to pay, a borrowed name), a code next to a code word, ad wording and `-AD` senders, bank and delivery wording.
5. What the rules leave open goes to a small model (32 KB, letter groups of 2–4), in `assets/model.bin`.

The answer has a kind and `sure`. Only a rule can set `sure`; the model alone never can. Automatic deletion needs `sure`.

## Known limits

Measured on invented messages (`app/src/test/resources`): 77 of 77, 37 of 38, and 30 of 34 on the hardest set. All misses are ads left in Companies or People. Real messages have not been measured yet.

## Changing it

Edit the rules in `Classifier.kt`, or the patterns in `tools/train.py` and run it, then run the unit tests. `CoreTest.sorting` fails if anything important could be deleted.

The All tab shows every kind but blocked. Companies are grouped by `Company.kt`: first by the sender's name, then by what its last 20 messages talk about; the rest go under Others.
