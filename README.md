# OTIUM Pay

Open-source Android tap-to-pay (HCE) app for de-Googled phones. Holds the Wallet role (Android 15+) and answers payment
AIDs with an EMV card from the [emv-card-simulator](https://gitlab.com/otium-hq/emv-card-simulator) fork (git submodule).

## Build

    git submodule update --init
    ./gradlew :app:testDebugUnitTest :app:assembleDebug

On-device tests (Pixel over adb). `connectedDebugAndroidTest` uninstalls the app afterwards, which drops the Wallet
role, so install and run instead:

    ./gradlew :app:installDebug :app:installDebugAndroidTest
    adb shell am instrument -w hq.otium.pay.test/androidx.test.runner.AndroidJUnitRunner

## Card setup

Run from the laptop with the phone attached:

```sh
./gradlew :app:cardSetup
```

It installs the app and its tests, then runs `CardSetupTest` on the phone. The test calls `POST /cards` and stores the card with MK_AC sealed by an Android Keystore AES key. The next tap personalises a Visa CVN 18 contactless card (AID A0000000031010, online-only, no ODA).

- The pay-server URL comes from `payServer.url` in `cfg.yml`. Set the real one in `~/.config/otium/cfg.local.yml`.
- The owner token comes from `PAY_OWNER_TOKEN` in the env (see `template-secrets.env`). It is never typed on, or stored on, the phone.
- Without its args `CardSetupTest` is skipped, so normal test runs never issue cards.

## Virtual card (no reader)

`./gradlew :app:virtualCard --args="<card.json> [host] [port]"` personalises the card from a `POST /cards` response body with the real `CardPersonaliser` and connects it to vsmartcard-vpcd (default `localhost:35963`), so a PC/SC terminal such as emvpt can tap it. It prints `card connected` once it is attached, and each power-off ends a tap. The ATC is kept in `<card.json>.atc` across taps and restarts. It is test code and is not in the APK.

## Device checks

| Phone / OS | Wallet role | Payment AIDs route to HCE | Status |
|---|---|---|---|
| Pixel 8, stock Android 16 (Google Wallet installed) | yes, granted via role prompt | registered: `dumpsys nfc` shows PaymentService as *DEFAULT* for PPSE and A0000000031010 | 2026-12-07; a real SELECT awaits a reader (ACR1252U) |
| LineageOS + microG | ? | ? | open: no LineageOS phone yet |
