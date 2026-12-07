# OTIUM Pay

Open-source Android tap-to-pay (HCE) app for de-Googled phones. Holds the Wallet role (Android 15+) and answers payment
AIDs with an EMV card from the [emv-card-simulator](https://gitlab.com/otium-hq/emv-card-simulator) fork (git submodule).

## Build

    git submodule update --init
    ./gradlew :app:testDebugUnitTest :app:assembleDebug

## Device checks

| Phone / OS | Wallet role | Payment AIDs route to HCE | Status |
|---|---|---|---|
| Pixel, stock Android (Google Wallet installed) | ? | ? | pending |
| LineageOS + microG | ? | ? | open: no LineageOS phone yet |
