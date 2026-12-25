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

Report: at most ten findings, the worst first; each with the screen, what confuses, and the smallest fix. Change nothing before the owner agrees, except plain bugs in the work in hand.
