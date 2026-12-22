# Tasks — SDK-0

1. [ ] Choose and record clean base/worktree and branch. Diff fork main e7efa62 plus feature branches with upstream 0.4.7 f42dc89. Preserve every present feature and all current working tree edits; document any deliberate port and do not force main/revert WIP.
2. [ ] Add `connected-device` metadata, minimal permissions and generated manifest service with automated invalid/explicit permission/capability collision tests. Keep audio/app-access existing behavior.
3. [ ] Add SDK Bluetooth central API with typed bounded scan/connect/GATT, a serialized session owner, reason-coded teardown, MTU/descriptor error handling and timeout/retry bounds. All framework imports/calls remain internal.
4. [ ] Add paired-request observer including variant, reason/event, explicit PIN variant input helper when allowed, timeout, expired bond and missing-system-dialog result. No silent privileged or OS security response.
5. [ ] Add SDK-connected FGS host lifecycle with safe no-unknown-session start/rebuild, capability gates and transparent rejected background-start state. Test generated service/notification controls and clean stop semantics.
6. [ ] Implement sample-tool checks and minimal `GetVersion`-guarded setting handoff; verify a consumer gets same data path service through exact pinned composite.
7. [ ] Gates: `openspec validate --all --strict`, `:plugin:test` and `:sdk:client:testDebugUnitTest` or exact host tests that govern changed modules (including fork-main additions), and sample `assembleDebug`. Document exact commands/output.
8. [ ] Physical gate, owner-run: record LP3/LightOS/SDK-server version, available peripherals, permissions and `ACTION_PAIRING_REQUEST` including raw unpublished variant+reason logs in a scratch export. A successful probe is an evidence-bearing session, not a claim about arbitrary firmware.
9. [ ] Produce signed? no: new exact SDK commit hash for app repos in their lockfiles/docs; request review. No merge/push or release.

## Forbidden

No edits to unrelated text input and Gradle WIP. No app-specific code, arbitrary manifest merging, privileged Package Marker override, imported GPL or full third-party KMP BLE stack, or fake success on unsupported bonding.
