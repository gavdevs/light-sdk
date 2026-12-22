# Add connected-device support

Status: proposed for SDK-0; no implementation authorized automatically by this delta.

## Why

Loop and Pebble Light require BLE scanning/GATT and observable bond handling, plus a persistent service while the user elects an active synchronized accessory. Upstream SDK 0.4.7 and fork main e7efa62 both lack API, permission, service and pairing-observation support.

## What Changes

- Establish a clean SDK feature branch without touching uncommitted existing main WIP; preserve current fork features while evaluating upstream 0.4.7 sync.
- Add a scoped `connected-device` capability and exact required Bluetooth/foreground-service manifest generation; no blanket arbitrary components.
- Expose Kotlin models and flows for scan/radio/GATT state, security capabilities, connect/subscription/lifecycle results.
- Observe bond requests with variant/reason records; support user PIN only where the platform legally allows ordinary apps. Pairing requests not answerable by that API remain manual/unsupported statuses.
- Provide an internal connectedDevice FGS host with explicit start/stop and event lifecycle used by registered app sessions. `tool` does not call startService/startForeground/getSystemService or declare its own components.
- Carry pending intent/results across SDK types, not raw framework objects in tool-visible models. `openBluetoothSettings` uses GetVersion guard where available.

## Impact

- Repositories: `gavdevs/light-sdk` only; single app-neutral primitive used by loop P0 and pebble-light P0.
- New manifest permissions: `BLUETOOTH_SCAN` (neverForLocation), `BLUETOOTH_CONNECT`, limited `FOREGROUND_SERVICE(_CONNECTED_DEVICE)`; exact generated components/tests. Legacy BLUETOOTH at a minSdk 34 target does not need new legacy privileges.
- Dependencies: minimal native Android only, avoid third-party Kable/Koin/GPL.
- New app-facing surface in sdk/client only, other existing features unchanged.

## Out of Scope

Overriding LightOS, `BLUETOOTH_PRIVILEGED`, `setPairingConfirmation`, `light_mode`, root/ADB runtime helpers, CDM or battery-optimization exemption before evidence, WHOOP/Pebble domain protocol, SMS, GPL libs, receiving other apps' notifications, auto-boot background link, hosted builder guarantees.

## Acceptance

Unit tests prove policy rejection outside capability, precise manifest generation and lifecycle state machine with unknown/retry/denied/error outcomes. A real bluetooth probe app on owner LP3 records scan/GATT/pairing variant. Pairing cannot be certified by these tests alone.
