set ignore-comments

export JAVA_HOME := env("JAVA_HOME", "/Applications/Android Studio.app/Contents/jbr/Contents/Home")
adb := env("ANDROID_HOME", home_directory() / "Library/Android/sdk") / "platform-tools/adb"

# Update Nod and Nod sandbox on the phone connected by USB
phone:
    # Checked first, so a missing phone doesn't cost a whole build.
    @"{{adb}}" -d get-state
    ./gradlew assembleDebug assembleSandbox
    "{{adb}}" -d install -r app/build/outputs/apk/debug/app-debug.apk
    "{{adb}}" -d install -r app/build/outputs/apk/sandbox/app-sandbox.apk
