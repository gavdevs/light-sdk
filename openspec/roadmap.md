# Light SDK wearable extensions — roadmap

## SDK-0 — add-connected-device

Scope: new safe radio/bond/lifecycle primitive required by both app probes. Not Appaccess (existing fork feature) and not building Pebble or WHOOP logic into SDK. Card produces new SHA for L0/P0. Clean explicit branch; preserve existing developer WIP and other modules.

## SDK-1 — add-notification-actions

After SDK-0 and before Pebble P2. Extend existing single app-access NLS to typed actions (including supported RemoteInput reply via root key plus original notification key), never raw PendingIntent in the tool. Verify dup-free events, permissions, callback expiration and error states. Pebble adapter uses selected single service to prevent double-listener collisions.
No SDK alteration needed for WHOOP; it is never given microphone/notification access for this.

## Why no stock library shortcut

These extensions intentionally cross official SDK boundaries. They are owner-selected and fork-only until upstream accepts them, with hosted build/submission left unclaimed. They do not circumvent validation in :tool or hide a second unmanifest service.
