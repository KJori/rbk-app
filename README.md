# Random Bonuskaart

Open the app and an Albert Heijn bonuskaart barcode is on screen, ready to scan. The cards come from
[randombonuskaart.nl](https://randombonuskaart.nl) and are stored on the phone, so the app works in
the supermarket without internet.

<p>
<img src="https://raw.githubusercontent.com/KJori/rbk-app/screenshots/1-card-light.png" width="200" alt="A card on screen">
<img src="https://raw.githubusercontent.com/KJori/rbk-app/screenshots/2-card-dark.png" width="200" alt="The same in dark theme">
<img src="https://raw.githubusercontent.com/KJori/rbk-app/screenshots/3-fullscreen.png" width="200" alt="Full-screen barcode">
</p>

Install from the F-Droid repo (F-Droid: Settings, Repositories, +):
`https://raw.githubusercontent.com/KJori/btoffwifiSSID/fdroid/repo?fingerprint=D838FC7B6FC333C2E41FA2EB66FDBF025C466BD79C551FA28ED9F633EB12C488`
or download the APK from the [latest release](https://github.com/KJori/rbk-app/releases/latest).

Package `local.rbk`, version 1.0. Android 7.0 or newer. Not affiliated with Albert Heijn or randombonuskaart.nl.

## Behaviour
- **Get cards** is the only thing that goes online. It reads `config.js` on randombonuskaart.nl for
  the number of barcodes (`codes: 4` today: all card IDs on the site map onto those few shared cards),
  then fetches each `/codes/N.svg` once and reads the barcode out of the SVG. New cards are added to
  the cache; cards already there stay. A failed refill changes nothing.
- Each time the app is opened, a random cached card shows (a different one than last time when
  there are several). Rotating the phone keeps the card. **Other card** switches.
- **Didn't work** drops the card on screen from the cache and keeps it out of later refills.
  "Removed cards" puts them all back.
- While a card is on screen the screen goes to full brightness and stays on (switchable).
  Tap the card for a full-screen barcode; tap or Back to close.
- Bars are drawn in whole pixels on white with quiet zones, also in dark theme.

## Adding a card source
Implement `CardSource` (`id`, `name`, `about`, `fetch(Net.Http)`) and add it to `Sources.ALL`.
`fetch` runs off the main thread and gets the network only through the `Http` it is handed.
It returns `Card`s, either from digits (`Card.ofDigits`, EAN-13) or from a bar pattern.
`SvgBarcode.parse` reads a barcode out of an SVG (one rect per bar, stroked lines, filled paths,
transforms, or an embedded PNG); `Ean13` encodes and decodes. Once there are several sources,
the "Source" row picks between them.

## Rebuild
Needs JDK 17 and an Android SDK with `build-tools;34.0.0` and `platforms;android-34`.
`ANDROID_SDK_ROOT=/path/to/sdk ./build.sh` writes `RandomBonuskaart.apk`.
`signing/release.jks` is the signing key (kept out of the repository); a rebuilt APK only installs
over the existing app if it is signed with the same key. `rtest/` holds the Robolectric test suite
(`rtest/ci.sh` after `./build.sh`); `rtest/svg/` has barcode SVGs from several generators.

GitHub Actions (`.github/workflows/build.yml`) builds and tests every push and renders screenshots
to the `screenshots` branch. With the repository secret `KEYSTORE_B64` (the keystore,
base64-encoded) the APK is release-signed, and a push to `main` with a new `versionName` publishes
a GitHub release with the APK and `fdroid-meta.tar.gz` (listing text, icon, screenshots).
The F-Droid repo in KJori/btoffwifiSSID picks up that release by itself (daily, or run its
workflow by hand).
