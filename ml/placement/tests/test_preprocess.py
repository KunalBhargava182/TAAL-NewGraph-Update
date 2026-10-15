import numpy as np
import pytest

from placement.preprocess import TARGET_SR, preprocess, resample_linear


def kotlin_resample(inp, from_rate, to_rate):
    """Line-by-line copy of PcgFeatureExtractor.resample."""
    ratio = from_rate / to_rate
    out = []
    for i in range(int(len(inp) / ratio)):
        src = i * ratio
        idx0 = min(max(int(src), 0), len(inp) - 2)
        frac = src - idx0
        out.append(inp[idx0] * (1 - frac) + inp[idx0 + 1] * frac)
    return np.array(out)


@pytest.mark.parametrize("sr", [4000, 44100])
def test_resample_matches_app(sr):
    x = np.random.default_rng(0).standard_normal(sr // 2)
    np.testing.assert_allclose(resample_linear(x, sr), kotlin_resample(x, sr, TARGET_SR), atol=1e-12)


def tone(freq, sr, secs=2.0):
    t = np.arange(int(sr * secs)) / sr
    return np.sin(2 * np.pi * freq * t)


@pytest.mark.parametrize("sr", [4000, 44100])
def test_output_rate_and_length(sr):
    y = preprocess(tone(100, sr), sr)
    assert TARGET_SR == 2000
    assert abs(len(y) - 2 * TARGET_SR) <= 1


@pytest.mark.parametrize("sr", [4000, 44100])
def test_passband_kept_stopband_removed(sr):
    def rms(f):
        y = preprocess(tone(f, sr), sr)[200:-200]  # drop filter edges
        return np.sqrt(np.mean(y**2))

    assert rms(100) == pytest.approx(1 / np.sqrt(2), rel=0.05)
    assert rms(5) < 0.01     # below 25 Hz
    assert rms(900) < 0.02   # above 400 Hz


def test_dc_removed():
    y = preprocess(tone(100, 4000) + 3.0, 4000)
    assert abs(y[200:-200].mean()) < 1e-3
