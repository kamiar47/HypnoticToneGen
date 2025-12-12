# HypnoticToneGen
HypnoticToneGen is a Java-based audio synthesizer that reads text instructions and generates WAV files. It supports mono/stereo tones, envelopes, phases, and mixing of unlimited signals.



🎵 HypnoticToneGen — Tone Synthesis & Piano Converter

This repository contains:

1. HypnoticToneGen (Java)

A deterministic tone generator that produces high-precision WAV audio

Supports mono, stereo, envelopes, phase control

Supports several line-based input formats



2. Piano Converter (Python)

Allows using piano key names (A0–C8) in the input file

Expands each piano key into 12 realistic partials

Outputs a new file ready for HypnoticToneGen




Both work together to let you design complex tones, chords, piano sounds, and procedural audio.


---

⭐ 1. HypnoticToneGen (Java)

✔ Overview

HypnoticToneGen.java reads a text-based tone description file and produces a stereo WAV file by additive synthesis.

The engine:

Evaluates every tone sample-accurately

Computes peak amplitudes with derivative zero-crossing search

Applies channel-specific normalization

Supports envelopes (linear / exponential)

Supports arbitrary phase per channel

Mixes unlimited tones


Output:
16-bit PCM WAV @ 44.1 kHz


---

⭐ 2. Supported Input Line Formats

Each non-comment line describes one tone.

Comma-separated values define parameters.
Format is auto-detected by argument count and content.


---

Most common formats

(1) 3 parameters

start, freq, duration

(2) 4 parameters

start, freq, duration, amplitude

(3) 5 parameters

start, freq, duration, amplitude, fade

(4) 6 parameters

start, freq, duration, amplitude, fade, channel

channel = mono | left | right | stereo

(5) 7 parameters

start, freq, duration, amplitude, fade, channel, shape

shape = linear | exp


---

Stereo & Phase formats

(6) 8 parameters

Auto-detected:

❖ Stereo mode

start, leftFreq, rightFreq, duration, amplitude, fade, channel, shape

❖ Mono with phase

start, freq, duration, amplitude, fade, channel, shape, phase

(7) 9 parameters

start, leftFreq, rightFreq, duration, amplitude, fade, channel, shape, phase

(8) 10 parameters

start, leftFreq, rightFreq, duration, amplitude, fade, channel, shape, phaseLeft, phaseRight


---

⭐ 3. Built-in Envelope

Linear:

env(t) = 1 - (t/fade)

Exponential:

env(t) = exp( -4.605 * t / fade )

Amplitude = amplitude * env(t)

If fade <= 0, envelope = 1.


---

⭐ 4. Piano Key System

Full 88-key set

Indexed from 0 to 87:

A0, A#0, B0,
C1, C#1, D1, D#1, E1, F1, F#1, G1, G#1,
...
C8

Accessed as:

key_set[0]  = "A0"
key_set[39] = "C4"
key_set[87] = "C8"

Piano frequency formula

Equal temperament:

f = 440 * 2^((midi - 69) / 12)


---

⭐ 5. Realistic Piano Partial Model

Each piano key expands to 12 sine partials.

Partial frequency:

f_n = f0 * ( n + γ n^2 )
γ = 0.003

Partial amplitude:

[1.00, 0.82, 0.67, 0.55, 0.45, 0.36,
 0.28, 0.22, 0.18, 0.14, 0.11, 0.09]

Partial fade:

fade_n = 5 / sqrt(n)

Envelope shape:

exp

This produces a warm, realistic piano decay.


---

⭐ 6. Piano Converter (Python)

Purpose

Allows using:

0, C4, 5
1.2, A3, 3, 0.8

Instead of numerical frequencies.

The converter:

Detects piano key names

Replaces each tone with 12 partials

Preserves all other parameters (start, duration, channels, phases…)

Writes a new file

Output file is fully compatible with HypnoticToneGen



---

⭐ 7. Usage

Convert piano-based file:

python piano_to_tones.py input.txt

Produces:

input_tones.txt

Expand that with:

java HypnoticToneGen input_tones.txt


---

⭐ 8. Python Script (included)

Your project includes:

piano_to_tones.py

Detects input formats 3–10 params

Expands piano key → partials

Forces mono + exp envelope for realism

Outputs tone lines ready for Java app



---

⭐ 9. Example Workflow

1️⃣ Write a musical score file:

0, C4, 5
0, E4, 5
0, G4, 5

2️⃣ Convert:

python piano_to_tones.py chords.txt

Produces:

chords_tones.txt   # expanded to 36 lines of partials

3️⃣ Generate audio:

java HypnoticToneGen chords_tones.txt

Produces:

chords_tones.wav

You now have a realistic synthesized piano chord.
