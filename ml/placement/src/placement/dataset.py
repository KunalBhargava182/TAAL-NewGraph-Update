"""Build the per-recording feature table and patient-level folds.

Run:  python -m placement.dataset --config config.yaml
Writes results/circor_features.csv.
"""
import argparse
from pathlib import Path

import numpy as np
import pandas as pd
import yaml
from sklearn.model_selection import GroupKFold

from . import REGION, SITE_TO_POINT
from .features import recording_features
from .io import list_circor, read_circor_patients, read_circor_segments, read_wav
from .preprocess import preprocess


def load_config(path):
    with open(path, encoding="utf-8") as f:
        return yaml.safe_load(f)


def build_circor_table(cfg, segmenter=None):
    """segmenter=None uses the CirCor .tsv beat labels; a TcnSegmenter uses the
    app's model instead, the way TAAL recordings (no labels) are processed."""
    patients = read_circor_patients(cfg["circor_dir"])
    rows, skipped = [], 0
    for rec in list_circor(cfg["circor_dir"]):
        x, sr = read_wav(rec.path)
        y = preprocess(x, sr, cfg["target_sr"], tuple(cfg["bandpass_hz"]), cfg["bandpass_order"])
        segs = read_circor_segments(rec.path.with_suffix(".tsv")) if segmenter is None else segmenter.segment(x, sr)
        f = None if segs is None else recording_features(y, cfg["target_sr"], segs, cfg["min_beats"])
        if f is None:
            skipped += 1
            continue
        meta = patients.loc[rec.subject] if rec.subject in patients.index else None
        f.update(
            file=rec.path.name,
            patient=rec.subject,
            site=rec.site,
            point=SITE_TO_POINT[rec.site],
            region=REGION[rec.site],
            murmur=meta["Murmur"] if meta is not None else "Unknown",
            age=meta["Age"] if meta is not None else "Unknown",
        )
        rows.append(f)
    return pd.DataFrame(rows), skipped


def patient_folds(df, n_splits=5, group_col="patient"):
    """GroupKFold by patient. Yields (train_idx, test_idx).
    Never split by recording: the same child's 4 sites must stay together."""
    gkf = GroupKFold(n_splits=n_splits)
    yield from gkf.split(np.zeros(len(df)), groups=df[group_col].to_numpy())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--config", default="config.yaml")
    ap.add_argument("--segmenter", choices=["tsv", "tcn"], default="tsv",
                    help="beat boundaries from CirCor labels (tsv) or the app's TCN model (tcn)")
    args = ap.parse_args()
    cfg = load_config(args.config)
    seg = None
    if args.segmenter == "tcn":
        from .segmenter import TcnSegmenter
        seg = TcnSegmenter(cfg["segmenter_model"])
    df, skipped = build_circor_table(cfg, seg)
    name = "circor_features.csv" if seg is None else "circor_features_tcn.csv"
    out = Path(cfg["results_dir"]) / name
    out.parent.mkdir(parents=True, exist_ok=True)
    df.to_csv(out, index=False)
    print(f"{len(df)} recordings, {df.patient.nunique()} patients, {skipped} skipped -> {out}")


if __name__ == "__main__":
    main()
