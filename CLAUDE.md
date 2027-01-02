# مسار (Masar)

Native Android life planner: Kotlin, Jetpack Compose, Material 3, Room. Arabic, right to left, all data on the phone, no internet permission. The owner does not code and writes Saudi Arabic: answer him in plain Saudi dialect, briefly, with English words in parentheses.

**This repository is public.** Never commit personal data, amounts, passwords, the signing key, or where the key is kept.

## Way of working
1. **Plan first.** A large change (a new screen, a change to stored data, more than about three files, anything hard to undo) starts with a short plan in plain words and waits for his yes. A small fix he asked for is done directly.
2. **Only what was asked.** Anything else that turns out to be needed is said first. More than one sensible way: ask which.
3. **Collected notes** are written down, not fixed, until he says to start.
4. A bug report is checked on the real file or screen first, then in code. Every fix gets a test that fails before it and passes after.
5. Before the code: write what he expects of each note, and look for every other place like it. The fix is general, never for the one file or screen he showed.
6. No version is handed over until «What always holds» in `/review-screens` passes on the whole app.
7. Nothing is called done before the build is green and the changed screens were looked at.

## Every thing on screen must earn its place
- A new user understands what it is, why it is there and what a touch does, without help. If it needs explaining, reword it or remove it.
- One thing lives in one place, under one name. No duplicates.
- A button says what it does («سجّل سداد 800»), not a question.
- What was typed is seen to be saved. Leaving a sheet with unsaved input asks: save or discard.
- Days that have passed are read only.
- Calm warnings, in clear words, not in alarm red.
- One digit system (0-9). No letter spacing and no italics on Arabic. Touch targets 48dp, text contrast 4.5:1.
- Pictures come from an image tool, never drawn by code.
- A screen has one job. The same things keep the same spacing (4dp grid) on every screen, and one strong colour is kept for what matters most.
- Light and dark are both looked at.
- The words of a button stay on one line, also with the phone's letters made large: shorten them, or put the buttons under each other.
- Every screen has a designed look for loading, for nothing yet, and for something that failed: he sees what is happening and what to do.
- The main button of a screen is within the thumb's reach, in its lower part, unless it belongs to the one card it acts on.

## Stored data: his real data is in the installed app
- An update never loses anything. No destructive migration.
- The Room schema now delivered is version 7 (`app/schemas`). Changing an entity means version 8 with a migration and a test.
- A change to stored data also goes into `data/Backup.kt`; older backups must still open.
- Bill reminders show names only on the lock screen, never amounts.
- The voice model is CC BY-NC 4.0: the app may not be sold with it, and the credits page stays.

## Map (`app/src/main/java/com/imjeex/masar`)
- `App.kt`, `LifeOps.kt`, `MoneyOps.kt`: what the app does, reminders. `data/`: entities, state, backup. `logic/`: days and time.
- `epub/`: EPUB books, read and cut into pages once (raise `EpubPages.VERSION` when that changes). A book he only looks into has a number below zero: it counts nowhere until he keeps it.
- `ui/`: screens. `Flow.kt`: how pages change; `Rolling.kt`: numbers that roll; `Moving.kt`: order by the finger. `reader/`, `pdf/`, `audio/`: books and the reading voice. `scene/`: the living village.
- `audio/Notes.kt`: where the notes at the foot of a page begin; the voice passes over them. `data/Money.kt` `log()`: all he ever paid; dates there follow the calendar.
- A day begins at the hour he chose (`prefs.dayStart`), not always at midnight: use `Days.of`.

## Build
There is no Android SDK in cloud sessions. Every push to `main` builds and tests on GitHub Actions; results go to the branch `ci-results`. `[phone]` in the commit message also runs the emulator (`ci-phone`). `[skip ci]` for changes that do not touch the app. After cloning, once: `git config core.hooksPath tools/hooks`.

Skills: `/build-apk`, `/review-screens`, `/microinteractions` (what a touch does: its feedback, its undo, its end; from [wondelai/skills](https://github.com/wondelai/skills), MIT, commit 5702729. Its numbers are for the web: the rules above win).
