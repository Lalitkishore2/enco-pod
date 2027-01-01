"""Measure the twelve BluetoothAudioProbeTest bursts captured by a virtual A2DP sink.

Usage: python android/check_audio_probe.py capture.sbc  (requires ffmpeg on PATH)
Use only the isolated test stream. The tone order and timing are part of the test.
"""
import cmath
import math
import struct
import subprocess
import sys

RATE = 16000


def tones(samples):
    # Merge brief SBC dropouts, but keep the 200 ms between test signals.
    spans = []
    for pos in range(0, len(samples) - 319, 320):
        block = samples[pos:pos + 320]
        if max(block) - min(block) < 12:
            continue
        if spans and pos - spans[-1][1] < 1280:
            spans[-1][1] = pos + 320
        else:
            spans.append([pos, pos + 320])
    for start, end in spans:
        if end - start >= 6200:
            mid = (start + end) // 2
            # 6016 samples is an integer number of cycles at all three frequencies.
            yield samples[mid - 3008:mid + 3008]


def level(samples, hz):
    turn = cmath.exp(2j * math.pi * hz / RATE)
    wave = 0j
    for sample in samples:
        wave = wave * turn + sample
    return 2 * abs(wave) / len(samples)


def measure(path):
    raw = subprocess.check_output([
        "ffmpeg", "-v", "error", "-f", "sbc", "-i", path,
        "-ac", "1", "-ar", str(RATE), "-f", "s16le", "-"
    ])
    result = []
    for burst in tones(struct.unpack(f"<{len(raw)//2}h", raw)):
        low, reference, high = (level(burst, hz) for hz in (125, 1000, 4000))
        if min(low, reference, high) < 1:
            raise SystemExit("A test frequency is missing or too quiet")
        result.append(20 * math.log10(low / high))
    if len(result) != 12:
        raise SystemExit(f"Expected twelve test signals, found {len(result)}")
    for i, name in enumerate(("shared", "shared compatibility", "player", "player compatibility")):
        flat, bass, treble = result[3*i:3*i+3]
        print(f"{name}: flat {flat:+.2f}, bass {bass:+.2f}, treble {treble:+.2f} dB")
        if abs(flat) > 2 or bass - flat < 6 or flat - treble < 6:
            raise SystemExit(f"{name} failed the contrast check")


if __name__ == "__main__":
    measure(sys.argv[1])
