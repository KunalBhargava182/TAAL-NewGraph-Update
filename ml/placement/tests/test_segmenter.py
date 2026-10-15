"""Mirror the Kotlin tests in taal-segmentation-core (ConstrainedDecodeTest,
PcgFeatureExtractorTest) so the Python port is held to the same behaviour."""
import numpy as np
import pytest

from placement.predict import single_verdict
from placement.segmenter import (constrained_decode, extract_features, hilbert_envelope,
                                 states_to_segments)


def one_hot(states):
    logits = np.zeros((4, len(states)), dtype=np.float32)
    logits[states, np.arange(len(states))] = 1.0
    return logits


def run(*parts):
    return np.concatenate([[s] * n for s, n in parts])


def test_legal_sequence_passes_through():
    s = run((0, 10), (1, 16), (2, 8), (3, 20), (0, 10))
    assert list(constrained_decode(one_hot(s))) == list(s)


def test_illegal_s1_to_s2_is_held_at_s1():
    s = run((0, 20), (2, 20))
    assert set(constrained_decode(one_hot(s))) == {0}


def test_short_mid_segment_is_absorbed():
    s = run((3, 30), (0, 20), (1, 5))  # systole run of 5 frames < minimum 16
    out = constrained_decode(one_hot(s))
    assert list(out[-5:]) == [0] * 5


def test_short_leading_segment_is_kept():
    s = run((0, 3), (1, 30))
    out = constrained_decode(one_hot(s))
    assert list(out[:3]) == [0, 0, 0]


def test_states_to_segments_uses_circor_labels():
    seg = states_to_segments(run((3, 20), (0, 10), (1, 16)))
    assert list(seg.label) == [4, 1, 2]
    assert seg.start.tolist() == pytest.approx([0.0, 0.1, 0.15])
    assert seg.end.iloc[-1] == pytest.approx(46 / 200)


def test_features_shape_and_finite():
    rng = np.random.default_rng(1)
    f = extract_features(rng.standard_normal(2000 * 5))
    assert f.shape == (12, 1000)
    assert np.isfinite(f).all()


def test_short_or_silent_rejected():
    assert extract_features(np.ones(1999)) is None
    assert extract_features(np.zeros(4000)) is None
    assert extract_features(np.random.default_rng(0).standard_normal(2000)) is not None


def test_hilbert_envelope_tracks_amplitude():
    t = np.arange(2000) / 2000
    env = hilbert_envelope(0.7 * np.sin(2 * np.pi * 80 * t))[200:-200]
    assert env.mean() == pytest.approx(0.7, rel=0.05)
    assert env.std() < 0.05


@pytest.mark.parametrize("site,p,expected", [
    ("AV", 0.9, "consistent with Aortic"),
    ("AV", 0.1, "this may not be Aortic, re-record?"),
    ("MV", 0.1, "consistent with Mitral"),
    ("TV", 0.55, "can't tell"),
    ("PV", float("nan"), "can't tell (no clear heartbeats)"),
])
def test_single_verdict(site, p, expected):
    assert single_verdict(site, p, margin=0.2) == expected
