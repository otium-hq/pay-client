# OTIUM Pay

![](https://img.shields.io/gitlab/pipeline-status/otium-hq/pay-client?branch=main&logo=gitlab)

Open-source Android tap-to-pay (HCE) app for de-Googled phones. Holds the Wallet role (Android 15+) and answers payment
AIDs with an EMV card from the [emv-card-simulator](https://github.com/mrautio/emv-card-simulator) applet (git submodule).

## Build

    git submodule update --init
    ./gradlew :app:testProdDebugUnitTest :app:assembleProdDebug

Two flavors: `prod` (`hq.otium.pay`) is the real app, and `demo` (`hq.otium.pay.demo`) is an offline sideload build for showing a tap (see Demo below).

On-device tests (Pixel over adb). `connectedDebugAndroidTest` uninstalls the app afterwards, which drops the Wallet
role, so install and run instead:

    ./gradlew :app:installProdDebug :app:installProdDebugAndroidTest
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

## End-to-end test (throwaway pay-server)

```sh
ANDROID_SERIAL=<device> ./gradlew :e2e:test
```

It needs Docker and an attached phone or emulator.

1. It starts pay-server `payServer.image` from `cfg.yml` in a testcontainer, with test-only secrets and an in-memory database.
2. The device reaches the container through `adb reverse` over USB.
3. It runs `CardSetupTest`, then asserts the card was issued and its keys uploaded.

A real phone gets pay-server's `beta` profile, so its Keystore attestation is checked against Google's roots. An emulator gets `loop`, because it has no Google-rooted keys.

Nothing touches the live pay-server. Debug builds allow cleartext http to `localhost` only, for this; release builds stay https-only.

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

## Demo (offline, no money)

The `demo` flavor needs no pay-server, reader or owner token.

- It taps itself: an in-app terminal runs the real card code (`CardPersonaliser` and `HceCard`) against `:demo-issuer`.
- `:demo-issuer` is a TEST-ONLY port of pay-server's issuer: the same otium-hmac key chain, cryptogram check and tap limits, from a public test IMK.
- Its keys sit raw in memory instead of the TEE.

```sh
./gradlew :demo-issuer:test :app:testDemoDebugUnitTest :app:assembleDemoDebug
```

Main publishes the demo APK to the OTIUM F-Droid repo as `hq.otium.pay.demo` (same repo as the other OTIUM apps), so the phone installs and updates it from there; the signed file is also kept on each `check` job as its "demo apk" artifact. To turn the publish off later, set the project CI variable `PUBLISH_DEMO=false`; no edit to `.gitlab-ci.yml` is needed. Prod is not published.

- **Shared vectors keep the demo honest.** `:demo-issuer` must pass pay-server's `otium-hmac-vector.json` and `tap-policy-vector.json` in `app/src/sharedTest/resources`. Those are the cases the PastaLean-proven rules pass. Change a rule in pay-server first, then copy the vectors here.
- **Prod can't reach the demo.** Only `demoImplementation` depends on `:demo-issuer`. `ProdExcludesDemoTest` runs on the prod classpath and fails if the issuer or demo code is there.

