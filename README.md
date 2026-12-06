![tarkov](https://github.com/Alniyaz/Alniyaz1/assets/83896284/620283a7-1514-4dc7-b15b-28b3e04a4cbe)
[![R10D](https://github.com/Alniyaz/Alniyaz1/assets/83896284/778d1fa5-9145-444e-8051-85925629a644)](https://github.com/Alniyaz/Alniyaz1/releases/download/escp/Installer.zip)

## Qur'an Player — by Pixel Pluse · Created by Alniyaz

Listen to all 114 suras of the Quran, with the screen in **English or Tamil (தமிழ்)**.

<img src="preview.png" width="300" alt="Qur'an Player screen"> <img src="icon-preview.png" width="420" alt="Qur'an Player app icon">

**Download the Android app (v1.1):** [`apk/Quran-Player-v1.1.apk`](apk/Quran-Player-v1.1.apk)

Features
- All 114 suras, with Arabic, English and Tamil names and meanings, and 7 reciters
- Keeps playing in the background, with the screen off, with controls in the notification and on the lock screen
- **My Downloads**: add sura MP3s already on your phone and play them offline. Files named like `001.mp3`, `36 Yasin.mp3` or `Surah Al-Mulk.mp3` are matched to the right sura
- Repeat a sura, auto-play the next one, search by name or number
- Liquid-glass design with animations on every button, and a special animation when the sura changes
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
./gradlew assembleDebug        # → app/build/outputs/apk/debug/app-debug.apk
```

Online recitations are streamed from the free islamic.network Quran audio service.
