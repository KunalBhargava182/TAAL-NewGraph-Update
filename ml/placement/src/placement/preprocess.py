"""Resample to the app's 2 kHz rate, then bandpass.

Mirrors taal-segmentation-core PcgFeatureExtractor so the Kotlin port can reuse
the segmenter's 2 kHz audio:
  - resample_linear  == PcgFeatureExtractor.resample (linear interpolation,
    no anti-alias filter)
  - bandpass         == PcgFeatureExtractor.sosFilter run forward, then over the
    reversed signal (zero initial state), so S1/S2 timing is not shifted.
TAAL records at 44,100 Hz, CirCor at 4,000 Hz.
"""
import numpy as np
from scipy.signal import butter, sosfilt

TARGET_SR = 2000  # PcgFeatureExtractor.TARGET_SR


def resample_linear(x, sr, target_sr=TARGET_SR):
    """Port of PcgFeatureExtractor.resample."""
    if sr == target_sr:
        return np.asarray(x, dtype=np.float64)
    ratio = sr / target_sr
    n_out = int(len(x) / ratio)
    src = np.arange(n_out) * ratio
    idx0 = np.clip(src.astype(np.int64), 0, len(x) - 2)
    frac = src - idx0
    return x[idx0] * (1.0 - frac) + x[idx0 + 1] * frac


def bandpass_sos(sr=TARGET_SR, low=25.0, high=400.0, order=4):
    """Coefficients to hard-code in Kotlin, same layout as PcgFeatureExtractor."""
    return butter(order, [low, high], btype="band", fs=sr, output="sos")


def bandpass(x, sos):
    """Forward then backward pass, zero initial state."""
    y = sosfilt(sos, x)
    return sosfilt(sos, y[::-1])[::-1]


def preprocess(x, sr, target_sr=TARGET_SR, band=(25.0, 400.0), order=4):
    """Remove DC, resample to target_sr, then bandpass."""
    x = np.asarray(x, dtype=np.float64)
    x = x - x.mean()
    y = resample_linear(x, sr, target_sr)
    return bandpass(y, bandpass_sos(target_sr, band[0], band[1], order))
