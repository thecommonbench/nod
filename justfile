set ignore-comments

export JAVA_HOME := env("JAVA_HOME", "/Applications/Android Studio.app/Contents/jbr/Contents/Home")
sdk := env("ANDROID_HOME", home_directory() / "Library/Android/sdk")
adb := sdk / "platform-tools/adb"
# Kept outside the project, so it can't be committed.
key := env("NOD_KEY", home_directory() / "nod-release.jks")
# SHA-256 of the public certificate in every release.
certificate := "131e1180cb12d2b4d04cf3251f439a0637cea9fc1b809d7a0e198de4475d3ea1"

# Update Nod dev and Nod sandbox on the phone connected by USB
phone:
    # Checked first, so a missing phone doesn't cost a whole build.
    @"{{adb}}" -d get-state
    ./gradlew assembleDebug assembleSandbox
    "{{adb}}" -d install -r app/build/outputs/apk/debug/app-debug.apk
    "{{adb}}" -d install -r app/build/outputs/apk/sandbox/app-sandbox.apk

# Create the key that signs public releases, once
key:
    @test ! -e "{{key}}" || { echo "{{key}} already exists"; exit 1; }
    umask 077 && "$JAVA_HOME/bin/keytool" -genkeypair -keystore "{{key}}" -alias nod -keyalg RSA -keysize 4096 -validity 20000 -dname CN=Nod

# Build build/nod.apk for GitHub Releases, asking for the key's password
release:
    @test -e "{{key}}" || { echo "No key at {{key}}. Run: just key"; exit 1; }
    ./gradlew testDebugUnitTest assembleRelease
    @just _sign "{{key}}" stdin

# Put a new version on GitHub Releases, asking for the signing key as base64 and then its password
publish:
    #!/usr/bin/env bash
    set -euo pipefail
    fail() { echo "$1" >&2; exit 1; }
    version=$(sed -n 's/.*versionName = "\(.*\)"/\1/p' app/build.gradle.kts)
    gh auth status >/dev/null 2>&1 || fail "Not signed in to GitHub. Run: gh auth login"
    git fetch -q --tags origin
    test -z "$(git status --porcelain)" || fail "Commit your changes first."
    test "$(git rev-parse HEAD)" = "$(git rev-parse origin/master)" || fail "Publish from master, after pushing it."
    ! git rev-parse -q --verify "refs/tags/v$version" >/dev/null || fail "v$version is already out. Raise versionCode and versionName in app/build.gradle.kts."

    umask 077
    dir=$(mktemp -d)
    terminal=$(stty -g)
    trap 'stty "$terminal"; rm -rf "$dir"' EXIT
    echo "Paste the signing key as base64, then press Enter twice. It stays hidden."
    # Read key by key, because a terminal cuts a pasted line at 1024 characters.
    stty -echo -icanon min 1 time 0
    encoded=""
    while IFS= read -r line && test -n "$line"; do encoded+=$line; done
    stty "$terminal"
    base64 -d <<< "$encoded" > "$dir/nod.jks" 2>/dev/null || fail "That isn't valid base64."
    printf "Password of the key: "
    password=""
    # A key copied with a line break at its end leaves an empty line behind.
    until test -n "$password"; do IFS= read -rs password; done
    echo
    # Android refuses an update signed with another key than the one before.
    cert=$(NOD_PASSWORD=$password "$JAVA_HOME/bin/keytool" -exportcert -alias nod -keystore "$dir/nod.jks" -storepass:env NOD_PASSWORD 2>/dev/null | shasum -a 256) || fail "The key doesn't open with that password."
    test "${cert%% *}" = "{{certificate}}" || fail "This isn't the key that signed the earlier releases."

    ./gradlew testDebugUnitTest assembleRelease
    NOD_PASSWORD=$password just _sign "$dir/nod.jks" env:NOD_PASSWORD
    gh release create "v$version" build/nod.apk --target "$(git rev-parse HEAD)" --title "Nod $version" --generate-notes \
        --notes "Needs Android 10 or newer. To install, open the APK on your phone and allow installing from this source if Android asks."

_sign keystore password:
    "{{sdk}}/build-tools/$(ls "{{sdk}}/build-tools" | sort -V | tail -1)/apksigner" sign --ks "{{keystore}}" --ks-pass "{{password}}" --out build/nod.apk app/build/outputs/apk/release/app-release-unsigned.apk
