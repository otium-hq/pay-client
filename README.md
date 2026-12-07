# OTIUM Pay

Open-source Android tap-to-pay (HCE) app for de-Googled phones. Holds the Wallet role (Android 15+) and answers payment
AIDs with an EMV card from the [emv-card-simulator](https://gitlab.com/otium-hq/emv-card-simulator) fork (git submodule).

## Build

    git submodule update --init
    ./gradlew :app:testDebugUnitTest :app:assembleDebug

## Device checks

| Phone / OS | Wallet role | Payment AIDs route to HCE | Status |
|---|---|---|---|
| Pixel 8, stock Android 16 (Google Wallet installed) | yes, granted via role prompt | registered: `dumpsys nfc` shows PaymentService as *DEFAULT* for PPSE and A0000000031010 | 2026-12-07; a real SELECT awaits a reader (ACR1252U) |
| LineageOS + microG | ? | ? | open: no LineageOS phone yet |
