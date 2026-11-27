#!/usr/bin/env python3
"""Render the original tanbur and tambourine duet and its matching gesture score."""

from array import array
from dataclasses import dataclass
import math
from pathlib import Path
import random
import sys
import wave

RATE = 22_050
STEP_MS = 142
BAR_STEPS = 16
TANBUR = 0
TAMBOURINE = 1
RIM, CENTER, SHAKE = range(3)
# Cents from D3. The ornamental second and third shade the opening tetrachord.
FRET_CENTS = {0: 0, 1: 117, 4: 391, 5: 501, 7: 702, 8: 803, 10: 997, 12: 1200}
# Each bar is grouped 3+2+3 eighth notes. Steps are sixteenths.
# Tanbur entries are (step, fret, intensity). Fractional steps are grace notes.
MELODY = (
    ((0, 0, 83), (3, 1, 53), (4, 4, 71), (6, 5, 81), (9, 4, 58),
     (10, 1, 72), (12, 0, 76), (14, 0, 53)),
    ((0, 1, 76), (2, 4, 81), (5.5, 4, 49), (6, 5, 85), (8, 7, 67),
     (10, 5, 74), (12, 4, 68), (14, 1, 59)),
    ((0, 4, 80), (2, 5, 69), (4, 7, 76), (6, 8, 85), (9, 7, 63),
     (10, 5, 78), (12, 7, 70), (13.5, 8, 44), (14, 7, 67)),
    ((0, 5, 79), (3, 4, 66), (5, 1, 67), (6, 0, 88), (10, 0, 62), (14, 1, 50)),
    ((0, 4, 78), (2, 5, 72), (4, 7, 76), (6, 10, 82), (8, 8, 69),
     (10, 7, 78), (12, 8, 68), (14, 10, 72)),
    ((0, 12, 87), (3, 10, 71), (4, 8, 66), (6, 7, 81), (8.5, 8, 46),
     (9, 7, 64), (10, 5, 75), (12, 4, 67), (14, 5, 68), (15, 7, 55)),
    ((0, 8, 84), (3, 7, 67), (4, 5, 70), (6, 4, 86), (9, 5, 57),
     (10, 4, 73), (12, 1, 69), (13.5, 4, 40), (14, 1, 62)),
    ((0, 0, 86), (3, 1, 57), (4, 4, 69), (6, 1, 76), (9, 1, 53),
     (10, 0, 91), (13, 0, 61)),
)
RHYTHM = (
    ((0, CENTER, 69), (4, RIM, 43), (6, RIM, 62), (8, RIM, 38),
     (10, CENTER, 63), (13, RIM, 53), (15, SHAKE, 43)),
    ((0, CENTER, 66), (3, RIM, 43), (6, RIM, 67), (9, SHAKE, 38),
     (10, CENTER, 61), (12, RIM, 47), (14, RIM, 52), (15, RIM, 37)),
    ((0, CENTER, 73), (4, RIM, 49), (6, RIM, 62), (8, RIM, 43),
     (10, CENTER, 62), (12, SHAKE, 49), (15, RIM, 49)),
    ((0, CENTER, 69), (4, RIM, 39), (6, CENTER, 56), (8, RIM, 34),
     (10, RIM, 55), (13, SHAKE, 41)),
)
DURATION_MS = len(MELODY) * BAR_STEPS * STEP_MS
FRAME_COUNT = round(DURATION_MS * RATE / 1000)
TAMBOURINE_ENTRY_MS = BAR_STEPS * STEP_MS


@dataclass(frozen=True, order=True)
class Event:
    time_ms: int
    instrument: int
    pitch: int
    intensity: int

    @property
    def audible(self):
        return self.instrument == TANBUR or self.time_ms >= TAMBOURINE_ENTRY_MS


def compose():
    timing = random.Random(71)
    events = []
    for bar, notes in enumerate(MELODY):
        rhythm = RHYTHM[bar % len(RHYTHM)]
        for instrument, part in ((TANBUR, notes), (TAMBOURINE, rhythm)):
            for step, pitch, intensity in part:
                time_ms = round((bar * BAR_STEPS + step) * STEP_MS)
                if step != 0:
                    # The drum anticipates the subdivision slightly.
                    time_ms += timing.randint(-9, 7) - 4 * (instrument == TAMBOURINE)
                intensity += timing.randint(-3, 3)
                events.append(Event(time_ms, instrument, pitch, intensity))
    return sorted(events)


def resonance(signal, start, hz, amplitude, decay_seconds, phase=0.0):
    """Add the damped response of one vibrating mode."""
    end = min(len(signal), start + round(decay_seconds * 7 * RATE))
    angle = math.tau * hz / RATE
    decay = math.exp(-1 / (decay_seconds * RATE))
    cosine = math.cos(angle) * decay
    sine = math.sin(angle) * decay
    x = amplitude * math.cos(phase)
    y = amplitude * math.sin(phase)
    for index in range(start, end):
        signal[index] += y
        x, y = cosine * x - sine * y, sine * x + cosine * y


def render_tanbur(event, rng, until_next_ms):
    frequency = 146.832 * 2 ** (FRET_CENTS[event.pitch] / 1200)
    strength = event.intensity / 100
    next_note = round(until_next_ms * RATE / 1000)
    signal = [0.0] * min(round(RATE * 1.3), next_note + round(RATE * 0.44))
    pluck_point = rng.uniform(0.075, 0.153)
    # An off-center pluck excites each harmonic in proportion to the
    # displacement at the pluck point. Upper modes lose energy more quickly.
    for partial in range(1, 21):
        amplitude = (
            strength * math.sin(math.pi * partial * pluck_point)
            / partial ** (1.22 - 0.18 * strength)
        )
        hz = frequency * partial * math.sqrt(1 + 0.000045 * partial ** 2)
        decay = 0.38 / partial ** 0.77
        resonance(signal, 0, hz, amplitude, decay)
        if partial <= 11:
            # The second string in the course is struck just after the first.
            detune = 1.0038 + (event.pitch / 12) * 0.001
            resonance(signal, 27, hz * detune, amplitude * 0.53, decay * 0.82)

    # Bowl and unfretted-string resonances color the attack and outlast the fret.
    body = [0.0] * len(signal)
    for hz, amplitude, decay in ((146.8, 0.015, 0.33), (220.0, 0.022, 0.17),
                                 (437.5, 0.045, 0.042), (801.0, 0.030, 0.024)):
        resonance(body, 0, hz, amplitude * strength, decay)
    previous_noise = 0.0
    fret_falloff = math.exp(-1 / (0.030 * RATE))
    remaining_fret = 1.0
    for index, direct in enumerate(signal):
        t = index / RATE
        if index >= next_note:
            remaining_fret *= fret_falloff
        noise = rng.uniform(-1, 1) if t < 0.022 else 0.0
        click = (noise - previous_noise) * math.exp(-t / 0.0035) * strength * 0.030
        previous_noise = noise
        # Ease the pick in and taper the remaining body vibration at the cutoff.
        attack = min(1.0, index / 25)
        release = min(1.0, (len(signal) - 1 - index) / (0.018 * RATE))
        signal[index] = (direct * remaining_fret + body[index] + click) * attack * release
    return signal


def render_tambourine(event, rng):
    strength = event.intensity / 100
    signal = [0.0] * round(RATE * 0.55)
    if event.pitch != SHAKE:
        center = event.pitch == CENTER
        membrane_strength = strength * (0.55 if center else 0.15)
        modes = ((174, 0.75, 0.053), (281, 0.32, 0.036), (392, 0.20, 0.026),
                 (553, 0.16, 0.014), (681, 0.12, 0.009))
        for hz, amplitude, decay in modes:
            resonance(signal, 0, hz * rng.uniform(0.986, 1.012),
                      membrane_strength * amplitude, decay)
    # Several loose pairs strike separately after the frame moves.
    spacing_ms = {CENTER: 4, RIM: 6, SHAKE: 22}[event.pitch]
    jingle_strength = strength * (0.28 if event.pitch == CENTER else 0.47)
    for pair in range(5):
        impact = round((pair * spacing_ms + rng.uniform(1, 6)) * RATE / 1000)
        pair_strength = jingle_strength * rng.uniform(0.56, 1.0)
        fundamental = rng.uniform(1600, 2450)
        for ratio, amplitude, decay in ((1.0, 0.21, 0.041), (1.31, 0.16, 0.027),
                                         (1.72, 0.12, 0.022), (2.22, 0.10, 0.016),
                                         (2.97, 0.06, 0.009)):
            resonance(signal, impact, fundamental * ratio,
                      pair_strength * amplitude, decay)
        low = 0.0
        for index in range(round(0.032 * RATE)):
            noise = rng.uniform(-1, 1)
            low += 0.48 * (noise - low)
            signal[impact + index] += (
                pair_strength * 0.37 * (noise - low) * math.exp(-index / (0.008 * RATE))
            )
    return signal


def add_room(bus, wraps):
    room_tail = 0.0
    if wraps:
        room_tail = bus[-1]
        for sample in bus[-80:]:
            room_tail += 0.29 * (sample - room_tail)
    room_input = [0.0] * FRAME_COUNT
    for index, sample in enumerate(bus):
        room_tail += 0.29 * (sample - room_tail)
        room_input[index] = room_tail
    for delay_ms, volume in ((19, 0.13), (37, 0.087), (61, 0.064),
                             (83, 0.046), (117, 0.028), (157, 0.017)):
        delay = round(delay_ms * RATE / 1000)
        if not wraps:
            for index in range(delay, FRAME_COUNT):
                bus[index] += volume * room_input[index - delay]
            continue
        for index, sample in enumerate(room_input):
            bus[(index + delay) % FRAME_COUNT] += volume * sample


def render_audio(events):
    rng = random.Random(126)
    strings = [0.0] * FRAME_COUNT
    percussion = [0.0] * FRAME_COUNT
    melody = [event for event in events if event.instrument == TANBUR]
    next_note_by_time = {
        event.time_ms: melody[(index + 1) % len(melody)].time_ms
        for index, event in enumerate(melody)
    }
    for event in events:
        start = round(event.time_ms * RATE / 1000)
        if event.instrument == TANBUR:
            until_next = (next_note_by_time[event.time_ms] - event.time_ms) % DURATION_MS
            strike = render_tanbur(event, rng, until_next)
            for offset, sample in enumerate(strike):
                strings[(start + offset) % FRAME_COUNT] += sample * 0.82
        else:
            # Preserve the shared random stream so the tanbur keeps the same plucks.
            strike = render_tambourine(event, rng)
            if event.audible:
                for offset, sample in enumerate(strike[:FRAME_COUNT - start]):
                    percussion[start + offset] += sample * 0.58

    # Only the string and its reflections carry through into the opening measure.
    add_room(strings, wraps=True)
    add_room(percussion, wraps=False)
    release_frames = round(0.060 * RATE)
    for remaining in range(release_frames):
        percussion[FRAME_COUNT - 1 - remaining] *= remaining / release_frames
    bus = [string + drum for string, drum in zip(strings, percussion)]
    average = sum(bus) / FRAME_COUNT
    scale = 0.88 * 32767 / max(abs(sample - average) for sample in bus)
    pcm = array("h", (round((sample - average) * scale) for sample in bus))
    if sys.byteorder != "little":
        pcm.byteswap()
    return pcm


def main():
    resources = Path(__file__).resolve().parents[2] / "shared/src/commonMain/composeResources/files"
    events = compose()
    pcm = render_audio(events)
    with wave.open(str(resources / "musicians_duet.wav"), "wb") as audio:
        audio.setparams((1, 2, RATE, FRAME_COUNT, "NONE", "not compressed"))
        audio.writeframes(pcm.tobytes())
    rows = [str(DURATION_MS)]
    rows.extend(f"{e.time_ms} {e.instrument} {e.pitch} {e.intensity}" for e in events if e.audible)
    (resources / "musicians_score.txt").write_text("\n".join(rows) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
