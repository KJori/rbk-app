# Random Bonuskaart

Open the app and an Albert Heijn bonuskaart barcode is on screen, ready to scan. The cards come from
[randombonuskaart.nl](https://randombonuskaart.nl) and are stored on the phone, so the app works in
the supermarket without internet.

<p>
<img src="https://raw.githubusercontent.com/KJori/rbk-app/screenshots/1-card-light.png" width="200" alt="A card on screen">
<img src="https://raw.githubusercontent.com/KJori/rbk-app/screenshots/2-card-dark.png" width="200" alt="The same in dark theme">
</p>

Install from the F-Droid repo (F-Droid: Settings, Repositories, +):
`https://raw.githubusercontent.com/KJori/btoffwifiSSID/fdroid/repo?fingerprint=D838FC7B6FC333C2E41FA2EB66FDBF025C466BD79C551FA28ED9F633EB12C488`

Package `local.rbk`, version 1.1. Android 7.0 or newer. Not affiliated with Albert Heijn or randombonuskaart.nl.

## Behaviour
- **Get cards** is the only thing that goes online. It reads `config.js` on randombonuskaart.nl for
  the number of barcodes (`codes: 4` today: all card IDs on the site map onto those few shared cards),
  then fetches each `/codes/N.svg` once and reads the EAN-13 number out of the SVG. New cards are
  added to the cache; a failed refill changes nothing.
- Each time the app is opened, a random cached card shows (a different one than last time when
  there are several). Rotating the phone keeps the card. **Other card** switches.
- **Remove this card** (in the Cards section, away from the big button so it is not hit by
  accident) drops the card on screen until the next Get cards.
- While a card is on screen the screen is at full brightness and stays on. Bars are drawn in
  whole pixels, black on white with quiet zones, also in dark theme.

## Adding a card source
Implement `CardSource` (`name`, `fetch(Net.Http)`) and point `MainActivity.source` at it; add a
picker once there are several. `fetch` runs off the main thread and gets the network only through
the `Http` it is handed, and returns `Card`s (EAN-13 digits). `SvgBarcode.parse` reads the number
out of an SVG (one rect per bar, stroked lines or filled paths, with translate/scale), `Ean13`
encodes and decodes.

## Rebuild
Needs JDK 17 and an Android SDK with `build-tools;34.0.0` and `platforms;android-34`.
`ANDROID_SDK_ROOT=/path/to/sdk ./build.sh` writes `RandomBonuskaart.apk`.
`signing/release.jks` is the signing key (kept out of the repository); a rebuilt APK only installs
over the existing app if it is signed with the same key. `rtest/` holds the Robolectric test suite
(`rtest/ci.sh` after `./build.sh`); `rtest/svg/` has barcode SVGs from several generators.

GitHub Actions (`.github/workflows/build.yml`) builds and tests every push and renders screenshots
to the `screenshots` branch. The F-Droid APK is built in KJori/btoffwifiSSID (listed in its
`fdroid/apps.txt`): its workflow clones this repository, builds it signed with the app key kept
there, and takes the listing from `fdroid/local.rbk.yml` and the `screenshots` branch. It does that
whenever `versionCode` in `app/AndroidManifest.xml` is new: bump it (and `versionName`) for a
release; it shows up after that workflow's daily run, or run it by hand there.
