# Pay Client 💳

![](https://img.shields.io/gitlab/pipeline-status/otium-hq/pay-client?branch=main&logo=gitlab)

> Android tap-to-pay (HCE) for de-Googled phones: single-use cryptogram keys from pay-server, held in the TEE.

## Diagrams

### Tap

```plantuml
participant terminal
participant payment_service
participant emv_card
participant keystore
participant pay_server

terminal -> payment_service: SELECT
payment_service -> emv_card: personalise at the next held key's ATC, SELECT
emv_card --> terminal: FCI (PDOL)
terminal -> payment_service: GPO (PDOL data)
payment_service -> emv_card: GPO
payment_service -> keystore: HMAC-SHA256 by the ATC's key (phone unlocked)
keystore --> payment_service: 8 bytes, then delete the key
payment_service --> terminal: GPO response with 9F26
terminal -> payment_service: deactivated
payment_service -> pay_server: POST /cards/{pan}/keys (signed by the sign key)
pay_server --> payment_service: wrapped single-use keys
payment_service -> keystore: import, unwrapped inside the TEE
```

> payment_service: the HCE service · emv_card: emv-card-simulator · keystore: Android Keystore (TEE)

