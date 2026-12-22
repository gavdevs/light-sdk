## ADDED Requirements

### Requirement: Connected device capability declares only necessary platform access
Tools SHALL explicitly opt in with `connected-device`; SDK SHALL generate minimal required Bluetooth and connectedDevice foreground-service permissions while rejecting manual tool service components and unauthorized capabilities.

#### Scenario: sample with capability
- **GIVEN** a valid tool declaring `connected-device`
- **WHEN** its manifest is generated
- **THEN** scan/connect and connected-device foreground permissions exist, the SDK service component exists, and no generic notification-listener, boot or privileged permission appears.

#### Scenario: ordinary tool unchanged
- **GIVEN** a tool without the capability
- **THEN** no new Bluetooth/service component or introduced Bluetooth API is available, and existing manifest tests stay green.

### Requirement: Observable bounded Bluetooth GATT session
The SDK SHALL expose typed serial radio operations and states to its client, without exposing Android Context/service APIs to tool source.

#### Scenario: GATT descriptor and command sequencing
- **WHEN** app chooses a device and profile
- **THEN** validate service-specific supports, serialize GATT callbacks and descriptor notification registration, deliver typed error when negotiation/subscription fails and prevent a competing session.

#### Scenario: Unavailable radio/permission/cancellation
- **WHEN** radio is down, grant denied, device gone, user cancels or an operation times out
- **THEN** return distinct bounded states and close the GATT connection without reporting ready or indefinitely retrying.

### Requirement: Bond requests are observed without hidden authorization
The SDK SHALL persist in-memory pairing variant/reason and bond state only for the registered current request, distinguish OS-only responses, and expose supported PIN-input and settings guidance without privileged APIs.

#### Scenario: OS dialog fails and pairing times out
- **WHEN** no system prompt draws before bond timeout
- **THEN** observe/report the captured event/variant/reason or explicit unknown, tear down failed connection and offer repair/manual instructions; never report connected from scan/GATT alone.

#### Scenario: legal PIN entry
- **WHEN** pairing requests PIN/PIN16 and app user enters a pin
- **THEN** invoke only the public typed-PIN reply on the app's participated request and update state from real bond callback; not answer PASSKEY or Confirmation through this path.

### Requirement: Connected device service lifetime is explicit
SDK SHALL host the elected connected-device session in a declared connectedDevice foreground service while keeping start/stop controlled by safe API with truthful process visibility.

#### Scenario: User starts active session
- **WHEN** the user starts an active session
- **THEN** start only as granted, publish a non-snooping visible status, feed its own session lifecycle and allow UI/safe system rebind to current status without restarting transport.

#### Scenario: Permission denied/service cannot start/stop requested
- **WHEN** permission is denied or start/stop fails
- **THEN** provide failure with actual reason and no persistent status/no hidden running radio. Upon stop close all callbacks and forget active job, not the selected historical model data unless requested separately.

### Requirement: Fork remains a complete companion SDK
Work SHALL preserve existing consumer compatibility and ensure the new feature branch does not overwrite unpublished working-tree changes.

#### Scenario: evaluation at pre change baseline
- **WHEN** code review compares baseline to changes
- **THEN** list preserved SDK changes and explicit baseline/merge choice with unit results for app-access, audio, tool metadata, and no cross-app wearable domain logic or GPL dependency in SDK.
