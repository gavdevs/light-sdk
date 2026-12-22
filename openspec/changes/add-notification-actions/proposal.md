# Add typed notification actions to app-access

Status: SDK-1 ahead of P2. Requires SDK-0/P0 experience and P0's authority decision to avoid duplicate NotificationListeners.

## Why and scope

Existing app-access can read title/body/dismiss/open while pebble-light needs watch actions, notifications-event filtering and RemoteInput reply. Extend the same SDK listener with stable identity, metadata/actions and a narrow reply API. No access to external raw PendingIntent, no default SMS role, no messages stored in logs, no second listening component.

## Requirements Affect

App-access listener preserves existing UI behavior/dismiss API. New versioned change events expose new/removed post keys. Reply only fills original RemoteInput result key and SDK invokes original PendingIntent; unsupported/expired/denied/cancelled report distinctly. Adapter/user filter remains application policy; SDK may only exclude generic own/ongoing/group dup noise with clear rules. Config filtering is local/no trackers.

## Out of Scope

SMS send from receiver, arbitrary notification Intent creation, cross-app permission escalation, voice transcription, Beeper/service integration, notification history beyond currently delivered queue. No SDK batch health/transport app knowledge.

## Acceptance

Unit and instrumented fake NLS actions demonstrate reply, ordinary action, expired/removed/negative cases; real grants on LP3 via available settings or documented `cmd notification allow_listener`, then selected app posts flow to watch and one action roundtrip without side-effecting the native inbox implicitly.
