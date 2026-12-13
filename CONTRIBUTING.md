# Contributing to Nod

Nod works in India today. We want it to watch phones everywhere, and that needs people who know the numbers and scams where they live.

## Ways to help

- **Code:** fix a problem or build something we've agreed on.
- **Words:** translate Nod, or make its text clearer.
- **Testing:** try Nod on your phone and tell us what broke, with the phone's model and Android version.
- **Your country:** tell us which numbers are official, and what scam callers usually say.

## How it works

1. **Talk first.** Start a [discussion](../../discussions) before you build anything bigger than a small fix.
2. **Make one change.** Work on your own branch and keep the change small.
3. **Test it.** Run the checks below. If you changed a screen, look at it in light and dark.
4. **Open a pull request.** Say what you changed, why, and how you checked it. Add screenshots for screens.

```sh
./gradlew testDebugUnitTest lintDebug    # the app
cd server && cargo test                  # the server
```

## What we won't accept

- Ads, tracking, analytics or accounts.
- Reading messages or recording calls.
- Uploading calls or contacts, or looking a number up online during a call.
- Labels that claim more than Nod knows.
- Real people's phone numbers, in code, tests or screenshots.
- Code, fonts or icons whose licence doesn't fit GPL-3.0.

## Licence

Nod is under [GPL-3.0](LICENSE). Anyone can use, change and share it, and any version they share must stay open under the same licence. What you contribute is shared under it too.
