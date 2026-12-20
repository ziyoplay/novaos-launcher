## NovaOS · Этап 5

Открывайте в Android Studio папку [tv](tv). Порядок запуска APK, привязки и проверки без сети описан в [инструкции для эмулятора](tv/EMULATOR.md). Для сервера и панели см. [проверку панели](server/CHECK.md). Сборка APK и установка на телевизор описаны в [инструкции по установке](tv/INSTALL.md). Включение Device Owner и проверка очистки после выезда (вход в YouTube, «Выезд», аккаунта нет) — в [проверке на телевизоре](docs/TV-CHECK.md).

Сейчас требуется Android 9 или новее. В APK хранится только начальный адрес сервера. Номер, гость и настройки поступают с сервера. Прежнее описание локального мастера и вебхука ниже относится к версии до переноса.

<details>
<summary>Предыдущая версия и снимки экранов</summary>

<div align="center">

# 📺 NovaOS

**A hotel TV launcher for Android TV**

Live channels, room service, guest Wi-Fi and hotel info on one home screen, built for the TV remote.

![Kotlin](https://img.shields.io/badge/Kotlin-2.5-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-TV-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-7.0%2B-34A853?logo=android&logoColor=white)
![Languages](https://img.shields.io/badge/UI-🇺🇿%20🇷🇺%20🇬🇧-lightgrey)

<img src="docs/screenshots/home.png" alt="NovaOS home screen" width="860">

</div>

## ✨ Features

| | |
|---|---|
| 📡 **TV channels** | M3U/HLS playlists played with ExoPlayer: a live preview next to the list, full screen on OK, and an XMLTV programme guide (now / next) |
| 🛎️ **Room service** | Menu with categories and a cart. Orders go as JSON to your webhook, or the guest is shown a summary to phone to reception |
| 📶 **Guest Wi-Fi** | Network name, password and a QR code the guest scans with a phone camera to join |
| 🌤️ **Weather & clock** | Current temperature from [Open-Meteo](https://open-meteo.com) (no API key needed) |
| ✉️ **Messages & events** | Welcome messages with an unread badge, plus a "Today at the hotel" schedule |
| 💆 **Spa & city guide** | Hotel services and nearby places |
| ⏰ **Alarm, casting, apps** | Shortcuts to the TV's alarm clock, screen casting and every installed app |
| 🌙 **Screensaver** | A clock, date and weather screen after idle time, and also a system screensaver (Dream) |
| 🔐 **Setup wizard** | 5 steps on first launch: language, hotel and room, Wi-Fi, screensaver, staff PIN |
| 🌍 **3 languages** | Uzbek, Russian and English, switchable from the home screen |

## 📸 Screenshots

<table>
  <tr>
    <td><img src="docs/screenshots/channels.png" alt="TV channels with live preview and programme guide"></td>
    <td><img src="docs/screenshots/room-service.png" alt="Room service menu and cart"></td>
  </tr>
  <tr>
    <td align="center">TV channels with live preview and programme guide</td>
    <td align="center">Room service</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/setup-wifi.png" alt="Setup wizard: guest Wi-Fi with live QR preview"></td>
    <td><img src="docs/screenshots/screensaver.png" alt="Screensaver"></td>
  </tr>
  <tr>
    <td align="center">Setup wizard: guest Wi-Fi</td>
    <td align="center">Screensaver</td>
  </tr>
</table>

## 🚀 Getting started

You need Android Studio (or JDK 17+ and the Android SDK).

```bash
git clone https://github.com/ziyoplay/novaos-launcher.git
cd novaos-launcher
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

### Install on a TV

1. On the TV, turn on **Developer options** (tap *Build number* 7 times under *Settings → About*), then turn on **USB / network debugging**.
2. Connect and install:
   ```bash
   adb connect <TV-IP>:5555
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
3. Press **Home** on the remote and choose **NovaOS** as the default launcher.

On Android 17+ the TV channels screen asks for local network access. This lets the app reach IPTV streams on the hotel LAN.

## ⚙️ Configuration

The hotel's content comes from [`app/src/main/assets/hotel_config.json`](app/src/main/assets/hotel_config.json):

```jsonc
{
  "hotelName": "Hotel Name",
  "roomNumber": "000",
  "guestName": "Guest Name",
  "checkoutTime": "12:00",
  "receptionPhone": "+000 00 000-00-00",
  "wifi": { "ssid": "Hotel_WiFi", "password": "change-me", "security": "WPA" },
  "weather": { "city": "Tashkent", "latitude": 41.2995, "longitude": 69.2401 },
  "playlistUrl": "https://example.com/playlist.m3u",
  "epgUrl": null,        // null → uses the playlist's url-tvg
  "webhookUrl": null,    // null → order summary is shown on screen
  "messages": [ ... ], "today": [ ... ],
  "roomService": { "currency": "сум", "categories": [ ... ] },
  "spa": [ ... ], "city": [ ... ]
}
```

The setup wizard values (hotel, room, guest, check-out, reception, Wi-Fi) take priority over the JSON. This way one APK can serve every room. To open the wizard again, go to **Settings → Initial setup**; it asks for the staff PIN.

<details>
<summary><b>Room service webhook format</b></summary>

When `webhookUrl` is set, every order is sent as a `POST` with `Content-Type: application/json`:

```json
{
  "room": "305",
  "guest": "Anna",
  "items": [{ "id": "b1", "name": "Омлет с зеленью", "quantity": 2, "price": 45000 }],
  "total": 90000,
  "currency": "сум",
  "createdAt": "2026-12-08T09:47:00Z"
}
```

Any `2xx` response counts as success. If the request fails, the guest is asked to phone reception.
</details>

## 🔒 Security

- The staff PIN is never stored. Only a salted SHA-256 hash is kept.
- After 5 wrong PIN attempts, input is locked for 30 seconds.
- App backup is turned off (`allowBackup="false"`).

## 🧪 Tests

```bash
./gradlew test
```

Unit tests cover the config parser, M3U and XMLTV parsing, Wi-Fi QR strings, weather, the setup/PIN logic and the order JSON.

## 🧱 Tech stack

Kotlin · Jetpack Compose for TV (`tv-material`) · Media3 ExoPlayer (HLS) · ZXing · AppCompat per-app languages · min SDK 24, target SDK 37

## 📄 Fonts

[Inter](licenses/Inter-OFL.txt) and [Manrope](licenses/Manrope-OFL.txt) are used under the SIL Open Font License.

</details>
