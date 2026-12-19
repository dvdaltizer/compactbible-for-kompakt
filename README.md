# CompactBible for the Mudita Kompakt

A Bible to read and to hear, with notes, highlights and reading plans. No AI. Made for E Ink, in black and white.

Made by Slow Pixels, not by Mudita.

## Get the app

It's in InkApps, Mudita's app store on the Kompakt, and at [slowpixels.com/compactbible](https://www.slowpixels.com/compactbible/). It's free.

## Build it

It's written in Kotlin with Jetpack Compose. You need JDK 17 and the Android SDK. Then run:

```
./gradlew assembleRelease
```

Without a key of your own, the build is signed with Android's debug key. An app you build yourself can't install over the one from InkApps or slowpixels.com, because the keys are different.

This is the code of version 1.1.14. I work on the apps privately and share the code here, so a few comments mention notes that aren't included.

## License

My code is under the [MIT license](LICENSE), © 2026 David Altizer. Other people's work in the app keeps its own license:

- **Bible texts:** the Berean Standard Bible, King James Version, World English Bible and Károli Biblia (1908) are in the public domain.
- **The Navigators Bible Reading Plan** in `PlanDays.kt` is © The Navigators. They allow copies for **non-commercial use** with their notice kept. The MIT license doesn't cover it. Take it out before any commercial use.
- **Libraries and fonts** are listed in [NOTICES.txt](app/src/main/assets/licenses/NOTICES.txt).

The license covers the code. It doesn't cover the Slow Pixels name, the app's name or its icon. If you publish your own version, give it a name and icon of its own.
