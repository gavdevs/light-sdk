# Tasks

1. [ ] Reconfirm SDK/app-access handles only one NLS and close authority decision from P0; reproduce permission API on runtime firmware.
2. [ ] Add SDK-owned stable notification key/action ID plus no-raw-Android DTOs, actionable labels, supported-button lifecycle/error mapping and a posted/removed ordered event queue with overflow fallback.
3. [ ] Implement RemoteInput reply and action calls that know original key/action/time/connect epoch, with real empty/denied/expired failures and no single action for every app.
4. [ ] Single-filter unit tests against own postings, group child duplicate and removed/reconnect; no logs of message text.
5. [ ] Verify sample UI + `:sdk:client` changed-module tests + `openspec validate --all --strict`; emit exact SDK SHA.
6. [ ] Hardware gate owner: grant listener and verify two actual LP3 events incl. an action/reply and a rejected/expired action before P2 done review.
