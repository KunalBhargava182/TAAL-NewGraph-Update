import numpy as np
import pandas as pd
import pytest

from placement.features import energy_db, find_beats, recording_features, spectral_centroid

SR = 2000


def synthetic(n_beats=5, s1_amp=1.0, s2_amp=2.0, freq=60.0):
    """Beats of S1 (0.1 s), systole (0.2 s), S2 (0.1 s), diastole (0.4 s).
    Returns the signal and matching CirCor-style segment table."""
    durs = [(1, 0.1, s1_amp), (2, 0.2, 0.01), (3, 0.1, s2_amp), (4, 0.4, 0.01)]
    sig, rows, t = [], [], 0.0
    for _ in range(n_beats):
        for label, d, amp in durs:
            n = int(round(d * SR))
            sig.append(amp * np.sin(2 * np.pi * freq * np.arange(n) / SR))
            rows.append((t, t + d, label))
            t += d
    return np.concatenate(sig), pd.DataFrame(rows, columns=["start", "end", "label"])


def test_energy_db_of_unit_sine():
    x = np.sin(2 * np.pi * 50 * np.arange(SR) / SR)
    assert energy_db(x) == pytest.approx(10 * np.log10(0.5), abs=1e-3)


def test_centroid_of_pure_tone():
    x = np.sin(2 * np.pi * 150 * np.arange(400) / SR)
    assert spectral_centroid(x, SR) == pytest.approx(150, abs=10)


def test_find_beats_needs_full_order():
    _, seg = synthetic(n_beats=3)
    assert len(find_beats(seg, SR)) == 3
    # Unlabelled (0) parts are skipped; a broken run is not a beat.
    broken = pd.concat([pd.DataFrame([(0, 0.5, 0)], columns=seg.columns), seg.iloc[2:]])
    assert len(find_beats(broken, SR)) == 2


def test_s2_twice_s1_amplitude_is_plus_6db():
    y, seg = synthetic(s1_amp=1.0, s2_amp=2.0)
    f = recording_features(y, SR, seg)
    assert f["s2_minus_s1_db"] == pytest.approx(20 * np.log10(2), abs=0.1)
    assert f["n_beats"] == 5
    assert f["s1_dur"] == pytest.approx(0.1)


def test_features_ignore_overall_gain():
    y, seg = synthetic()
    a = recording_features(y, SR, seg)
    b = recording_features(y * 0.05, SR, seg)
    for k in ["s2_minus_s1_db", "s1_rel_db", "s2_rel_db", "s1_centroid", "sys_minus_dia_db"]:
        assert a[k] == pytest.approx(b[k], abs=1e-6)


def test_too_few_beats_returns_none():
    y, seg = synthetic(n_beats=2)
    assert recording_features(y, SR, seg, min_beats=3) is None
