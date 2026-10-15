"""Per-beat placement features, summarised as the median per recording.

Every feature is a ratio or a shape measure, so the result does not depend on
stethoscope gain or volume. That matters when moving from Littmann (CirCor)
to TAAL.
"""
import numpy as np
import pandas as pd

from .io import DIASTOLE, S1, S2, SYSTOLE

EPS = 1e-12
BEAT_ORDER = [S1, SYSTOLE, S2, DIASTOLE]

FEATURES = [
    "s2_minus_s1_db",    # main cue: positive at base, negative at apex
    "s1_rel_db",         # S1 energy relative to whole recording
    "s2_rel_db",
    "s1_centroid",       # Hz
    "s2_centroid",
    "s1_dur",            # seconds
    "s2_dur",
    "sys_minus_dia_db",  # murmur / noise in systole vs diastole
]


def energy_db(x):
    return 10.0 * np.log10(np.mean(np.square(x)) + EPS)


def spectral_centroid(x, sr):
    if len(x) < 8:
        return np.nan
    mag = np.abs(np.fft.rfft(x * np.hanning(len(x))))
    f = np.fft.rfftfreq(len(x), 1.0 / sr)
    return float((f * mag).sum() / (mag.sum() + EPS))


def find_beats(segments, sr):
    """Turn labelled segments into beats.

    segments: DataFrame with start, end (s), label. Works for CirCor .tsv and,
    later, for our TCN segmenter output converted to the same form.
    Returns a list of 4 (start_sample, end_sample) pairs: S1, sys, S2, dia.
    Only complete S1-sys-S2-dia runs count; unlabelled (0) parts are skipped.
    """
    seg = segments[segments.label != 0].reset_index(drop=True)
    labels = seg.label.to_numpy()
    beats = []
    for i in range(len(seg) - 3):
        if list(labels[i : i + 4]) != BEAT_ORDER:
            continue
        rows = seg.iloc[i : i + 4]
        beats.append([(int(round(s * sr)), int(round(e * sr))) for s, e in zip(rows.start, rows.end)])
    return beats


def beat_features(y, sr, beat, rec_db):
    s1, sys_, s2, dia = (y[a:b] for a, b in beat)
    if min(len(s1), len(sys_), len(s2), len(dia)) < 4:
        return None
    return {
        "s2_minus_s1_db": energy_db(s2) - energy_db(s1),
        "s1_rel_db": energy_db(s1) - rec_db,
        "s2_rel_db": energy_db(s2) - rec_db,
        "s1_centroid": spectral_centroid(s1, sr),
        "s2_centroid": spectral_centroid(s2, sr),
        "s1_dur": len(s1) / sr,
        "s2_dur": len(s2) / sr,
        "sys_minus_dia_db": energy_db(sys_) - energy_db(dia),
    }


def recording_features(y, sr, segments, min_beats=3):
    """Median of per-beat features. y must already be preprocessed at sr.
    Returns None if fewer than min_beats usable beats."""
    rec_db = energy_db(y)
    rows = [f for b in find_beats(segments, sr) if (f := beat_features(y, sr, b, rec_db))]
    if len(rows) < min_beats:
        return None
    out = pd.DataFrame(rows)[FEATURES].median().to_dict()
    out["n_beats"] = len(rows)
    return out
