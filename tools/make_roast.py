"""Builds res/raw/roast.ogg: robot voice, then a sad trombone. Needs espeak-ng, ffmpeg, numpy."""
import subprocess, wave, sys, os
import numpy as np
SR = 44100
LINE = "You little bitch! You trying to scroll?"
subprocess.run(["espeak-ng", "-v", "en-gb", "-s", "150", "-p", "35", "-a", "180", "-w", "/tmp/v.wav", LINE], check=True)
subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", "/tmp/v.wav", "-ar", str(SR), "-ac", "1", "/tmp/v2.wav"], check=True)
with wave.open("/tmp/v2.wav") as w:
    voice = np.frombuffer(w.readframes(w.getnframes()), np.int16) / 32768.0
def note(f0, f1, dur, wob):
    t = np.arange(int(SR * dur)) / SR
    f = np.linspace(f0, f1, t.size) * (1 + wob * np.sin(2 * np.pi * 6 * t))
    ph = 2 * np.pi * np.cumsum(f) / SR
    s = sum(np.sin(k * ph) / k ** 1.2 for k in range(1, 9))
    return s * np.minimum(1, t / .04) * np.minimum(1, (dur - t) / .08)
horn = np.concatenate([note(311, 305, .3, 0), note(294, 288, .3, 0), note(277, 271, .3, 0), note(262, 233, 1.0, .025)])
n = lambda x: x / np.abs(x).max()
mix = np.concatenate([n(voice) * .95, np.zeros(int(SR * .1)), n(horn) * .7])
with wave.open("/tmp/r.wav", "wb") as w:
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((mix * 32000).astype(np.int16).tobytes())
subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", "/tmp/r.wav", "-c:a", "libvorbis", sys.argv[1]], check=True)
