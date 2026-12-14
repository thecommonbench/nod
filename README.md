<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/logo-dark.svg">
    <img src="docs/logo-light.svg" alt="Nod" width="260">
  </picture>
</p>

<p align="center"><b>Know who's calling, before you pick up.</b><br>A free scam and spam call shield for Android phones in India.</p>

<p align="center"><a href="../../releases">Download the APK</a> · <a href="#build-it">Build it</a> · <a href="server/README.md">Run the server</a></p>

## Why Nod

A scam call works by rushing you. Nod gives you a calm second to think. It tells you what it knows about a caller, and you decide.

- **Your calls are yours.** Nod checks every call on your phone and never looks a number up online. Your calls and contacts are never uploaded.
- **Only what's needed.** No account, ads or tracking. Nod never asks to read your messages or record your calls.
- **Honest labels.** Nod says only what it can know. A call from abroad is "Suspicious", not "Scam", and banks' 1600 numbers are never marked as spam.
- **Calm, not scary.** Clear words, one friendly face and no alarms. Urgent calls still get through: someone who calls twice within 3 minutes always rings, unless you blocked them.
- **Open to everyone.** Free for good, in English and Tamil, with all of its code here to check.

## What it does

- Labels unknown callers while the phone rings, and can mute the risky ones
- Blocks the numbers you choose
- Stays quiet at night, and lets everyone through when you're expecting a call
- Explains common scams in plain words, even offline
- Can be your phone app too, with calls, contacts and a keypad, if you want it

You can choose to share the numbers you tag, to help warn others. That's off by default. It sends only the number, the tag and a random ID, and turning it off deletes what you sent.

## Install

Get the APK from [Releases](../../releases). Nod needs Android 10 or newer. Some Xiaomi, Vivo, Oppo and Realme phones may hide its call label. Nod hasn't been tested on those yet.

## Build it

Open the project in Android Studio, or run:

```sh
./gradlew assembleDebug
```

Nod works on its own, without a server. To send out a shared list of reported numbers, [run your own](server/README.md).

With [just](https://just.systems) installed, `just phone` puts two test apps on a phone connected by USB. Both can sit beside the Nod from Releases:

- **Nod dev** has your latest changes and works with real calls, once you allow it to check them.
- **Nod sandbox** is filled with made-up contacts and calls, for testing speed.

## Docs

- [Philosophy](docs/philosophy.md): the ideas that settle our choices
- [Architecture](docs/architecture.md): where to start, what must stay true, and why

## Contribute

Nod works in India today. With people who know the numbers and scams in other countries, it can work there too. Start in [Discussions](../../discussions), then read [how to contribute](CONTRIBUTING.md).

## Licence

[GPL-3.0](LICENSE). The fonts and Phosphor icons keep [their own licences](licenses).
