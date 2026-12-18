# MinRetro Launcher

MinRetro Launcher is a small Android launcher with a flat, text-first design. It shows a large clock, a short list of Home apps, and an A-Z list for every installed app.

## Features

- Home with five text tiles by default. You choose the apps in Launcher Settings.
- All Apps with search and an A-Z quick jump.
- Launcher Settings with PUZZLE and HOME switches for each app.
- An arithmetic gate before a puzzle app opens.
- Android system bars handle Back, Home, and Recents.
- One release APK of about 1 MB.

## Build

```bash
./gradlew :app:assembleRelease
./gradlew :app:bundleRelease
```

The APK is in `app/build/outputs/apk/release/`. The App Bundle is in `app/build/outputs/bundle/release/`.

Before release, add your own signing key in `app/build.gradle.kts`.

## Set as Home

Open MinRetro Launcher, press Home on your device, and choose MinRetro Launcher when Android asks for the default Home app.

## License

MIT. See [LICENSE](LICENSE). The original copyright notice is kept.
