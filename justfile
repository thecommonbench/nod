set ignore-comments

export JAVA_HOME := env("JAVA_HOME", "/Applications/Android Studio.app/Contents/jbr/Contents/Home")
sdk := env("ANDROID_HOME", home_directory() / "Library/Android/sdk")
adb := sdk / "platform-tools/adb"
# Kept outside the project, so it can't be committed.
key := env("NOD_KEY", home_directory() / "nod-release.jks")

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
    "{{sdk}}/build-tools/$(ls "{{sdk}}/build-tools" | sort -V | tail -1)/apksigner" sign --ks "{{key}}" --out build/nod.apk app/build/outputs/apk/release/app-release-unsigned.apk
