# Test log for 1.4

1. Recorded the [predictions](protocol.md) locally before the targeted regressions. The baseline is Enco Pod 1.3. The prior OPPO readback is historical evidence only.
2. Replayed the application logic with inconsistent slot responses. Tests exposed missing selection, a mismatched active ID and false activation. Requiring both new reads passed the checks. Windows tests also exposed cached state overriding the current ID.
3. Tried unfamiliar paired names and audio transports. The old selector rejected the unknown pair. The initial JVM transport test hit Android initialization first. After isolating that dependency, a separate run confirmed the old filter rejected LE and the revised media checks passed. Added equal-name, missing-name, wrong-route and generic UI cases.
4. Exercised missing or closed player sessions, session fallback and switching to the alternate equalizer. Initial tests failed without the corresponding behavior. With both paths implemented the suite checks cleanup, band mapping, channel readback and the absence of simultaneous shared and player inserts.
5. A flat substitute failed the processed-signal checks. Generated the Cinema and flat comparison, measured relative levels at ten frequencies and checked the fade at both ends. See [measurements](findings.md).
6. The first device run caught the missing Playback options control. The package check initially found no player panel. Added the controls and panel, then reran package checks and the Android 15 tests. Release results are recorded in [verification](../../VERIFICATION.md).

No new earbud writes were part of these experiments. The test fixtures do not include personal addresses, location data or raw user audio.
