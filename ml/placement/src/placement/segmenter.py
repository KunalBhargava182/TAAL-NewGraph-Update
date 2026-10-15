"""Python port of the app's TCN heart-sound segmenter, for research only.

Mirrors, without modifying, the frozen Kotlin in taal-segmentation-core:
  - PcgFeatureExtractor.extract    -> extract_features
  - CardiacSegmenter.constrainedDecode -> constrained_decode
and runs taal-segmentation/src/main/assets/tcn_c200_cardiac_seg.onnx (read-only)
with onnxruntime, like TcnSegmenterRunner.segment.

Use it to get beat boundaries for TAAL recordings, which have no .tsv labels.
"""
from pathlib import Path

import numpy as np
import pandas as pd
from scipy.signal import butter, sosfilt

from .preprocess import TARGET_SR, resample_linear

FEAT_FS = 200
SPF = TARGET_SR // FEAT_FS  # 10
NUM_CLASSES = 4
EPS = 1e-8
NORMALISER_PERCENTILE = 0.995
OUTLIER_HEADROOM = 4.0
MEL_NFFT = 128
LEGAL_NEXT = {0: 1, 1: 2, 2: 3, 3: 0}
MIN_FRAMES = {0: 10, 1: 16, 2: 8, 3: 20}
MODEL_SHA256 = "e0cab7866d5051109aa6d263cfb77f5cf54e79f96cf892f5d6e4982843d9cde9"

# Same design as the SOS constants hard-coded in PcgFeatureExtractor.
BAND_SOS = [butter(4, band, btype="band", fs=TARGET_SR, output="sos")
            for band in ([20, 50], [50, 100], [100, 200])]

# (start bin, weights) copied from PcgFeatureExtractor.MEL_BANDS
MEL_BANDS = [
    (7, [0.00146484375, 0.00390625, 0.00634765625, 0.0087890625, 0.01123046875, 0.011328125, 0.008886719, 0.006445312, 0.004003906, 0.0015625]),
    (12, [0.0011718750, 0.0036132813, 0.006054687, 0.008496094, 0.0109375, 0.011621093, 0.009179687, 0.006738281, 0.004296875, 0.0018554688]),
    (17, [0.0008789062, 0.0033203126, 0.005761719, 0.008203125, 0.010644531, 0.011914062, 0.009472656, 0.00703125, 0.004589844, 0.0021484375]),
    (22, [0.0005859375, 0.0030273437, 0.005468750, 0.007910157, 0.010351563, 0.01220703125, 0.009765625, 0.00732421875, 0.0048828125, 0.00244140625]),
]

# CardiacSegmenter states -> CirCor .tsv labels used by features.find_beats
STATE_TO_LABEL = {0: 1, 1: 2, 2: 3, 3: 4}


def _hilbert_kernel(half=31):
    h = np.zeros(2 * half + 1)
    for k in range(1, half + 1, 2):
        h[half + k] = 2.0 / (np.pi * k)
        h[half - k] = -2.0 / (np.pi * k)
    return h


HILBERT = _hilbert_kernel()


def normaliser(audio, max_abs):
    mags = np.sort(np.abs(audio))
    p = mags[min(max(int((len(mags) - 1) * NORMALISER_PERCENTILE), 0), len(mags) - 1)]
    return max_abs if p <= 0 else min(max_abs, OUTLIER_HEADROOM * p)


def hilbert_envelope(x):
    h = np.convolve(x, HILBERT, mode="same")
    return np.sqrt(x * x + h * h)


def max_pool(x, n_frames):
    return np.maximum(x[: n_frames * SPF].reshape(n_frames, SPF).max(axis=1), 0.0)


def hr_channel(env_low, n_frames):
    hr = np.zeros(n_frames, dtype=np.float32)
    win, step = FEAT_FS * 4, FEAT_FS
    min_lag, max_lag = int(0.33 * FEAT_FS), int(1.5 * FEAT_FS)
    last, start = 0.5, 0
    while start + win <= n_frames:
        seg = env_low[start : start + win].astype(np.float64)
        c = seg - seg.mean()
        full = np.correlate(c, c, mode="full")[win - 1 :]  # full[lag] = sum c[i]c[i+lag]
        lags = np.arange(min_lag, min(max_lag, win))
        best = lags[np.argmax(full[lags])]
        last = float(np.clip((60.0 * FEAT_FS / best - 40.0) / 140.0, 0.0, 1.0))
        hr[start : min(start + step, n_frames)] = last
        start += step
    hr[start:] = last
    return hr


def coarse_mel(x, n_frames):
    padded = np.zeros(len(x) + MEL_NFFT)
    padded[MEL_NFFT // 2 : MEL_NFFT // 2 + len(x)] = x
    window = 0.5 * (1.0 - np.cos(2.0 * np.pi * np.arange(MEL_NFFT) / MEL_NFFT))
    idx = np.arange(n_frames)[:, None] * SPF + np.arange(MEL_NFFT)[None, :]
    power = np.abs(np.fft.rfft(padded[idx] * window, axis=1)) ** 2
    bands = np.zeros((4, n_frames))
    for b, (start, w) in enumerate(MEL_BANDS):
        bands[b] = 10.0 * np.log10(power[:, start : start + len(w)] @ np.asarray(w) + 1e-10)
    return bands


def _percentile_normalize(ch):
    s = np.sort(ch)
    n = len(s)
    if n < 2:
        return ch
    p2, p98 = s[int(n * 0.02)], s[int(n * 0.98)]
    return (ch - p2) / (p98 - p2) if p98 - p2 > 1e-10 else np.zeros_like(ch)


def _clip_and_scale(ch):
    p98 = np.sort(ch)[int(len(ch) * 0.98)]
    ch = np.clip(ch, 0.0, p98)
    m = ch.max()
    return ch / m if m > 1e-10 else ch


def _group_normalize(a, b):
    s = np.sort(np.concatenate([a, b]))
    n = len(s)
    p2, p98 = s[int(n * 0.02)], s[int(n * 0.98)]
    if p98 - p2 > 1e-10:
        return (a - p2) / (p98 - p2), (b - p2) / (p98 - p2)
    return np.zeros_like(a), np.zeros_like(b)


def extract_features(audio_2k):
    """12 x nFrames float32 features, or None (under 1 s or silent)."""
    audio = np.asarray(audio_2k, dtype=np.float32)
    if len(audio) < TARGET_SR:
        return None
    max_abs = float(np.abs(audio).max())
    if max_abs < 1e-10:
        return None
    x = np.clip(audio / normaliser(audio, max_abs), -1.0, 1.0).astype(np.float64)
    n = len(audio) // SPF

    env = [max_pool(hilbert_envelope(sosfilt(sos, x).astype(np.float32).astype(np.float64)), n)
           for sos in BAND_SOS]
    ratio = env[0] / (env[1] + EPS)
    d_low, d_mid = np.gradient(env[0]), np.gradient(env[1])
    hr = hr_channel(env[0], n)
    mel = coarse_mel(x, n)
    delta = np.zeros(n)
    if n > 2:
        delta[1:-1] = (mel[:, 2:] - mel[:, :-2]).sum(axis=0) / 8.0
        delta[0], delta[-1] = delta[1], delta[-2]

    feats = [_percentile_normalize(e) for e in env]
    feats.append(_clip_and_scale(ratio))
    feats.extend(_group_normalize(d_low, d_mid))
    feats.append(hr)
    feats.extend(_percentile_normalize(m) for m in mel)
    feats.append(_percentile_normalize(delta))
    return np.stack(feats).astype(np.float32)


def constrained_decode(logits):
    """Port of CardiacSegmenter.constrainedDecode. logits: (4, T)."""
    raw = np.argmax(logits, axis=0)
    t_len = len(raw)
    cleaned = np.empty(t_len, dtype=np.int64)
    cleaned[0] = raw[0]
    for t in range(1, t_len):
        prev = cleaned[t - 1]
        cleaned[t] = raw[t] if raw[t] == prev or raw[t] == LEGAL_NEXT[prev] else prev
    result = cleaned.copy()
    seg_start = 0
    for t in range(1, t_len + 1):
        if t == t_len or result[t] != result[t - 1]:
            if t - seg_start < MIN_FRAMES[int(result[seg_start])] and seg_start > 0:
                result[seg_start:t] = result[seg_start - 1]
            if t < t_len:
                seg_start = t
    return result


def states_to_segments(states):
    """200 Hz state labels -> DataFrame(start, end, label) in CirCor .tsv form."""
    change = np.flatnonzero(np.diff(states)) + 1
    starts = np.concatenate([[0], change])
    ends = np.concatenate([change, [len(states)]])
    return pd.DataFrame({
        "start": starts / FEAT_FS,
        "end": ends / FEAT_FS,
        "label": [STATE_TO_LABEL[int(states[s])] for s in starts],
    })


class TcnSegmenter:
    """Loads the app's ONNX model once; segment() mirrors TcnSegmenterRunner.segment."""

    def __init__(self, model_path):
        import onnxruntime as ort

        self.model_path = Path(model_path)
        self.session = ort.InferenceSession(str(self.model_path), providers=["CPUExecutionProvider"])
        self.input_name = self.session.get_inputs()[0].name

    def logits(self, feats):
        return self.session.run(None, {self.input_name: feats[None]})[0][0]

    def segment(self, x, sr):
        """Raw mono audio -> segments DataFrame, or None (too short / silent)."""
        feats = extract_features(resample_linear(np.asarray(x, dtype=np.float64), sr))
        if feats is None or feats.shape[1] < 32:
            return None
        return states_to_segments(constrained_decode(self.logits(feats)))
