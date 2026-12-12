# Nod server

Works out which numbers to warn about and sends signed updates to the app. Phones sync once a day in the background; calls never wait for it.

| Request | What it does |
|---|---|
| `GET /v1/numbers` | The signed list of reported numbers |
| `GET /v1/content` | The signed guides, matching words, number series and corrected texts |
| `POST /v1/reports` | Tags from people who turned on "Help others" |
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

At least 5 phones must report it, on at least 2 different days, and most must agree. Scam tags count most, loan agents less and telemarketers least. New phones count for less, reports fade with a 45-day half-life, and they are deleted after 180 days. The exact rules are in `src/score.rs`. The 140, 1600 and 1601 series can never be listed.

`nod-server list | unlist <number>` overrides the score, for example when someone appeals. `undecide` returns the number to the score.
