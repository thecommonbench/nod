# Nod server

Works out which numbers to warn about and sends signed updates to the app. Phones check for updates about once an hour. Opt-in reports get a separate background upload after a short wait, with the hourly job as a fallback. Android can delay both jobs. Incoming calls use the list on the phone.

| Request | What it does |
|---|---|
| `GET /v1/numbers` | The signed list of reported numbers |
| `GET /v1/content` | The signed guides, matching words, number series and corrected texts |
| `POST /v1/reports` | Up to 50 opt-in tags. Returns `accepted`, `invalid` or `deferred` for each entry, in request order. |
| `DELETE /v1/devices/{id}` | Deletes everything one phone has sent |

## Run it

```sh
cargo run -- keygen                         # once; prints both keys
NOD_SIGNING_KEY=... cargo run -- serve      # http://127.0.0.1:8080
```

Keep `NOD_SIGNING_KEY` out of git and back it up: installed apps refuse updates signed with any other key.

| Setting | Default | |
|---|---|---|
| `NOD_SIGNING_KEY` | none | Required to serve |
| `NOD_DATABASE` | `nod.db` | SQLite file |
| `NOD_CONTENT` | `../content/content.json` | Checked again every hour |
| `NOD_ADDRESS` | `127.0.0.1:8080` | |
| `NOD_BEHIND_PROXY` | unset | Set it only behind a proxy that adds `X-Forwarded-For` |

The server speaks plain HTTP, so put it behind a proxy that adds HTTPS. Release builds of the app refuse anything else.

## Connect the app

Put the address and public key in `gradle.properties`. Without them Nod never goes online.

```properties
nod.server=https://nod.example
nod.key=...
```

To try it on an emulator, use `http://127.0.0.1:8080` in a debug build and run `adb reverse tcp:8080 tcp:8080`.

## Send an update without an app release

Edit `content/content.json` and **raise `version`**; phones ignore a file that isn't newer. `texts` replaces any app text by its name in `strings.xml`, for example `{"en": {"waiting_title": "..."}}`. A file with mistakes is refused and the old one stays.

## How a number gets listed

At least five installations first seen seven or more days before their reports must explicitly tag the number Scam, across at least two days of reports. The same number needs at least four weighted Scam points and 80% weighted agreement against Fine or Delivery. A new installation's vote weighs 0.3 and does not qualify for the five votes. Telemarketer and LoanAgent do not contribute to the scam score. Reports have a 45-day half-life and are deleted after 180 days. The 140, 1600 and 1601 series can never be listed.

Each installation has one vote per number. Changed numbers are checked every five minutes or when 100 are queued. Withdrawing all reports wakes the publisher. An hourly sweep handles aging and expiry. The server publishes only if the list changes during those checks. It accepts up to 50 changed votes per installation per UTC day, plus withdrawals. The phone retries deferred votes later. Installations are identified by random IDs; the age and vote thresholds discourage casual manipulation but do not prove that each ID is a separate person.

`nod-server list | unlist <number>` overrides the score, for example when someone appeals. `undecide` returns the number to the score.
