---
name: review-screens
description: Reviews Masar's screens as a first-time user before the owner sees them. Use after any change to a screen, before delivering a version, or when he asks to check the app (راجع الشاشات، افحص التطبيق).
---
# Review the screens as a new user

Pictures: `shots/` on the branches `ci-results` (every screen, day, night, large letters, narrow phone) and `ci-phone` (emulator). Look at the pictures; reading code is not enough.

For every screen, and every line, button and number on it, ask:
1. **What is it?** Would someone who never saw the app know, in his own words?
2. **What for?** What does he gain from it? Nothing: propose removing it.
3. **What does a touch do?** Looks touchable but is not, or the other way round?
4. **Then what?** What happens after saving, tomorrow, after seven days, when it is finished, when it is empty?
5. **Is it elsewhere too?** The same thing twice, two names for one thing, one name for two things.
6. **Does it agree?** Two places on the screen that contradict each other (finished, yet «باقي 121 صفحة»).
7. **Can he lose something?** Typed and not saved, no sign that it was saved, no way back.
8. **Can he read and reach it?** Contrast 4.5:1, targets 48dp, nothing cut or overlapping, large letters.

Then walk through the daily paths in the emulator pictures: open, tick a habit, write the day, start a session, read and listen, add an appointment, enter a spending.

## What always holds, on every screen
Checked by tests that walk the whole app, not one screen, before every version. A failure stops the delivery.
1. **Back** goes one step, to the very place he came from, at the same scroll position, and never to a screen he did not pass. Both the phone's back and the arrow.
2. **Every touch shows** in each number that depends on it, on every screen that shows that number.
3. **Undo is whole:** a tick taken off, or a thing deleted, leaves everything as if it had not been.
4. **A sum matches its title:** it counts what stands under it and nothing else.
5. **A feature works where it stands,** without moving him to another view.
6. **With the app closed** reminders and the end of a session arrive on time. The emulator does not show what a maker's battery saver does: say so when delivering.
7. **No machine words:** file names, tags or codes never reach the screen, whatever a file holds.
8. **Any input:** new names, empty lists, long texts and files from other programs, not only the example he sent.
9. **A full bar or chart** has a real limit or total behind it.

Report: at most ten findings, the worst first; each with the screen, what confuses, and the smallest fix. Change nothing before the owner agrees, except plain bugs in the work in hand.
