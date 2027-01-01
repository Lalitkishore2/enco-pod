# Earbud controls and custom EQ in Enco Pod 1.4

The three predictions in [the protocol](protocol.md) produced independently testable cases. [Evidence and references](../COMPATIBILITY.md) describes the Bluetooth and audio interfaces.

## Pair selection

The old name gate excluded paired devices with unfamiliar names. The transport check also excluded LE headsets. The new selection is by bonded address on Android, with separate checks for a matching media route and the OPPO control channel. On Windows, paired audio devices and render endpoints can supply the general controls. Device names and Bluetooth codecs alone provide no evidence for an ANC command.

## Custom EQ feedback

An edited record with the right gains could be accepted without a selected flag. A selected record could disagree with the active preset ID. Both are false positives. Both apps now require a matching curve, selection and active ID after the write. A saved draft, an accepted write, an active preset and an audible effect are distinct outcomes. The user's report remains consistent with a player bypassing an Android effect or the firmware reporting a setting without applying it. The evidence does not isolate the cause on the Poco.

## Playback

A player can announce a session to the app or launch its equalizer panel. These paths allow direct session effects. Shared effects are a fallback. The alternative equalizer maps the curve to the driver's actual bands and gain limits. It cannot preserve every narrow adjustment. Only a compatible connected route may play the built-in comparison.

The Cinema comparison sample measured +3.002, +3.000, +2.006, +1.002, +0.001, −0.998, +1.002, +2.002, +1.003 and +2.002 dB relative to flat in ascending band order. The largest deviation from target was below 0.01 dB. This measures generated PCM before playback. Separate driver checks read parameters. Neither test measures the earbud output or proves another app's audio traverses that effect.

See [verification](../../VERIFICATION.md) for test totals, the upgrade check and remaining hardware checks.
