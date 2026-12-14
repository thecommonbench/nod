# Architecture

Only what the code can't tell you: where to start, what must stay true, and why.

Nod is an Android app that works alone, plus an optional server that sends it signed data. They never talk during a call.

## Start here

| To change | Read first |
|---|---|
| How a call is judged | `call/Rules.kt`, then `call/CallScreener.kt` |
| The label and the question after a call | `call/CardWindow.kt`, `call/AfterCallActivity.kt` |
| Nod as the phone app | `phone/CallService.kt`, `phone/Line.kt`, `phone/People.kt` |
| Updates and shared tags | `sync/Sync.kt`, `server/src/pack.rs` |
| Which numbers get listed | `server/src/score.rs`, [server README](../server/README.md) |
| Guides, scam words, number series | `content/content.json` |

App paths are under `app/src/main/kotlin/app/nod`.

## What must stay true

- **Checking a call never uses the network.** A lookup would tell a server who is calling.
- **When in doubt, ring.** Android allows 5 seconds to answer. Nod stops at 3 and lets the call through.
- **The user's tag beats every other rule**, except while Nod is paused, when every call rings.
- **1600 and 1601 numbers always ring unless the user blocked them, and 140 numbers are never called spam.** TRAI, India's telecom regulator, requires apps not to mark these series as spam.
- **Contacts and the call log are never copied or sent.** Nod reads them only while it is the phone app.
- **Updates carry data, never code.** The app refuses a wrong signature or an older version.
- **Opting out of sharing deletes what was sent**, even if the phone is offline at that moment.

## Choices that look odd

- **`decide()` has no Android code**, so every rule can be unit tested. Add the test before the rule.
- **The number list is searched on disk**, because a call may have just woken Nod and there is no time to load it.
- **Android doesn't give Nod the caller's name**, only the number. That's why labels are about numbers, not people.
- **Signatures use P-256, not Ed25519**, because Android 10 can't check the latter.
- **Without a server address at build time, Nod never goes online** and can't show "Likely scam". Everything else works.
