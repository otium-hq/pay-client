# OTIUM Pay

Open-source Android tap-to-pay (HCE) app for de-Googled phones. Holds the Wallet role (Android 15+) and answers payment
AIDs with an EMV card from the [emv-card-simulator](https://github.com/mrautio/emv-card-simulator) applet (git submodule).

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

It installs the app and its tests, then runs `CardSetupTest` on the phone (contract 1 in `research/otium-pay.md`).

1. The phone makes an attested wrap key and sign key in Keystore, and pay-server issues an `otium-hmac` card bound to them.
2. pay-server then sends up to 5 single-use cryptogram keys, one per ATC. They are wrapped to the phone's key, so they never appear in app memory.

The phone never holds a master key. Each tap re-personalises the simulator card at the next key's ATC, and HceCard fills 9F26 with that key's HMAC. The TEE allows this only within 60 s of an unlock, so the flow is: unlock, then tap. After each tap the phone asks pay-server for more keys, signing the request with its sign key.

- The pay-server URL comes from `payServer.url` in `cfg.yml`. Set the real one in `~/.config/otium/cfg.local.yml`.
- The owner token comes from `PAY_OWNER_TOKEN` in the env (see `template-secrets.env`). It is never typed on, or stored on, the phone.
- Without its args `CardSetupTest` is skipped, so normal test runs never issue cards.

## Virtual card (no reader)

Test code, not in the APK. It connects a card to vsmartcard-vpcd (default `localhost:35963`) so a PC/SC terminal such as emvpt can tap it. It prints `card connected` once attached, and each power-off ends a tap.

- `PAY_OWNER_TOKEN=… ./gradlew :app:virtualCard --args="otium-hmac <pay-server url> [host] [port]"` runs the shipped profile.
  - It does what the phone does, with software keys: card setup, single-use keys per ATC, a fresh card per tap, and a replenish after each tap.
  - It prints `card <pan>`.
  - Its keys have no attestation chain, so pay-server must accept unattested keys in its loop config.
- `./gradlew :app:virtualCard --args="<card.json> [host] [port]"` runs the `visa-cvn18` lab card from a `POST /cards` body. The ATC is kept in `<card.json>.atc`.

The otium-hmac reference for pay-server (`WrappedKeyServer.kt` and `otium-hmac-vector.json`) lives in `app/src/sharedTest`, shared by the JVM and device tests.

## Device checks

| Phone / OS | Wallet role | Payment AIDs route to HCE | Status |
|---|---|---|---|
| Pixel 8, stock Android 16 (Google Wallet installed) | yes, granted via role prompt | registered: `dumpsys nfc` shows PaymentService as *DEFAULT* for PPSE and A0000000031010 | 2026-12-07; a real SELECT awaits a reader (ACR1252U) |
| LineageOS + microG | ? | ? | open: no LineageOS phone yet |
