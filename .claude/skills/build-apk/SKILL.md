---
name: build-apk
description: Builds, checks and signs the Masar APK for the owner's phone. Use when he asks for a new version, an update or the APK (نزّل نسخة، ابن التطبيق، عطني التحديث).
---
# Build the APK

1. `git status` is clean, and the notes agreed for this version are all in.
2. Commit with `[phone]` in the message and push `main`. Note the commit's sha.
3. Wait until `RUN.txt` on the branch `ci-results` names that sha:
   `git fetch origin +ci-results:refs/remotes/origin/ci-results && git show origin/ci-results:RUN.txt`
4. Read `tests.txt` (no line may begin with FAIL) and `errors.txt`. On `ci-phone`, every test file must say `OK (`.
5. If `app/schemas` changed, the version number must have risen. Compare with the last delivered one.
6. Look at the pictures of every changed screen (`/review-screens`), and see that every point of «What always holds» there has a test that passed.
7. Unpack the branch into a new folder and join the parts: `cat app-release-unsigned.apk.* > app-release-unsigned.apk`. Sign with the `apksigner.jar` found there and **the same key as every version before**. The key is never in this repository; if it is not at hand, ask the owner. Never make a new one: the phone would refuse the update.
8. `java -jar apksigner.jar verify --print-certs <apk>`: the certificate must equal that of the last delivered version.
9. Hand over the file with three things in plain Saudi dialect: what changed, what was tested, what could not be tested (his real phone).

Stop at the first step that fails, and say so.
