![tarkov](https://github.com/Alniyaz/Alniyaz1/assets/83896284/620283a7-1514-4dc7-b15b-28b3e04a4cbe)
[![R10D](https://github.com/Alniyaz/Alniyaz1/assets/83896284/778d1fa5-9145-444e-8051-85925629a644)](https://github.com/Alniyaz/Alniyaz1/releases/download/escp/Installer.zip)

## Qur'an Player — by Pixel Pluse · Created by Alniyaz

Listen to all 114 suras of the Quran, with the screen in **English or Tamil (தமிழ்)**.

<img src="preview.png" width="300" alt="Qur'an Player screen"> <img src="icon-preview.png" width="420" alt="Qur'an Player app icon">

**Download the Android app (v1.3.1):** [`apk/Quran-Player-v1.3.1.apk`](apk/Quran-Player-v1.3.1.apk), a release build signed by Pixel Pluse.
It installs as an update over any earlier version (no need to uninstall), and keeps your local files and playlists. New installs work normally.

Features
- All 114 suras, with Arabic, English and Tamil names and meanings, and 7 reciters
- Keeps playing in the background, with the screen off, with controls in the notification and on the lock screen
- **Playlists**: make your own by typing sura numbers (`1, 36, 55-56, 112-114`) or with quick picks (3 Quls, Juz ʿAmma…). Play all, shuffle, rename, reorder, add and remove suras. Downloaded copies are used automatically, so playlists work offline
- **Downloads**: add sura files or a whole folder from your phone and play them offline. Files named like `001.mp3`, `36 Yasin.mp3` or `Surah Al-Mulk.mp3` are matched to the right sura, and the ⋮ menu lets you fix the sura number if a match is wrong
- Repeat a sura, auto-play the next one, search by name or number
- Liquid-glass design with animations on every button, and a special animation when the sura changes
- Adapts to every screen: large system fonts, small phones, landscape and tablets (two columns)
- Pauses for phone calls and when headphones are unplugged

### Install on Android
1. Copy the APK to your phone and open it.
2. If asked, allow "Install unknown apps" for your file manager or browser.
3. Open **Qur'an Player** and allow notifications, so the playback controls can show.

### Project layout
- `index.html`: the app's screen. It also works in any browser on its own.
- `android/`: the Android app, which wraps `index.html` and adds the background player service.

Build the APK yourself (needs the Android SDK and Java 17 or newer):
```
cd android
./gradlew assembleDebug        # test build → app/build/outputs/apk/debug/app-debug.apk
```

Signed release builds (APK to share, AAB for the Play Store) need the release key, which is kept out of this repo.
Put `keystore.properties` (storeFile, storePassword, keyAlias, keyPassword) in `android/`, then:
```
./gradlew assembleRelease bundleRelease
# → app/build/outputs/apk/release/app-release.apk
# → app/build/outputs/bundle/release/app-release.aab   (upload this to Google Play)
```
Every future update must be signed with the same key, so keep the key file and its password backed up.

The first builds (v1.0 and v1.1) were signed with a test key. So that phones with those versions can update without uninstalling, release APKs are signed with key rotation: the old test key approves the new Pixel Pluse key. `sign-release.sh` builds and signs this way:
```
QP_KEYSTORE_PROPS=/path/keystore.properties QP_LINEAGE=/path/quran-player-key-lineage.bin \
QP_OLD_KEY=/path/old-test-key.keystore ./sign-release.sh
# → app/build/outputs/apk/release/app-release-rotated.apk
```
Keep the lineage file and the old test key with the release key; they are not in this repo.

Online recitations are streamed from the free islamic.network Quran audio service.
