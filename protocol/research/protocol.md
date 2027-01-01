# Earbud compatibility and EQ checks, 1.4

## Predictions before the targeted checks

1. The old connection gate will reject an ordinary paired audio device with an unrecognized name and restrict audio to classic A2DP. Test matching bonded addresses separately from model control eligibility, with LE media, other addresses, missing names and non-media outputs as controls. Only the existing OPPO profile may open its proprietary channel.
2. A custom preset record can pass the save check even when the active EQ ID disagrees. Reproduce this using the known OPPO slot layout with inconsistent, delayed and stale replies. Expect a fix to require a fresh list, matching active ID and selected flag. Built-in controls should keep working.
3. An Android shared effect can report the requested settings while a particular player bypasses it. Compare a shared request to explicit cooperative playback sessions. Check the two channels, fallback, cleanup, and a direct, digitally processed comparison signal. Driver readback and digitally processed samples cannot establish the sound at the listener's ears.

Use captured data offline. Do not alter earbud memory. Use only the Android emulator for device tests and test the Windows UI offscreen. Treat support for unknown models as a capability check. Do not infer firmware commands from Bluetooth names or codecs.
