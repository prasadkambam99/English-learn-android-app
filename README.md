# Fluent Fast

An Android app to speak English correctly and fluently, fast. It is for people who already know English but mix up verbs (was/were, is/are, have been) or don't know which sentence to use.

## What's inside
- **Daily 10**: about 10 minutes of mixed practice. Old mistakes and weak topics come first.
- **Right Verb**: is/are, was/were, tenses, do/does, verb patterns (63 questions)
- **Right Sentence**: what to say in real situations: work, interviews, phone calls (31)
- **Fix the Mistake**: common Indian-English errors like "Myself…", "revert back", "I am having" (35)
- **Speak It**: say the sentence out loud. The app checks the key grammar words and your speed in words per minute (40)
- After every question you can **listen** to the correct sentence and **say it** yourself
- Mistakes come back until you get each one right twice. Weak topics are shown on the home screen.

## Build
GitHub Actions builds the APK on every push (`.github/workflows/build.yml`).
Get it from **Releases → latest → FluentFast.apk**.

## Add more questions
Edit the text files in `app/src/main/assets/`. Each file has its line format written at the top.
