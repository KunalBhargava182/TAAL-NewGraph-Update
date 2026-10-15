"""Run the placement check on a folder of recordings.

Run:  python -m placement.predict C:/taal_placement --config config.yaml
Files: <personID>_<pointCode>_raw.wav (TAAL) or CirCor <patient>_<SITE>.wav.
The named point is treated as the claimed placement; for Phase 4 it is the
verified truth, so a summary of accuracy is written too.

Beat boundaries come from the app's TCN segmenter (TAAL has no .tsv labels).
Models are trained on the fly from the CirCor feature table (default: the one
built with the same TCN segmenter, so training matches inference).
"""
import argparse
from pathlib import Path

import numpy as np
import pandas as pd
from sklearn.metrics import balanced_accuracy_score

from . import REGION, SITE_TO_POINT, SITES
from .dataset import load_config
from .features import FEATURES, recording_features
from .io import Recording, parse_circor_name, parse_taal_name, read_wav
from .preprocess import preprocess
from .segmenter import TcnSegmenter
from .session import APEX, BASE, add_relative_features, complete_sessions
from .train_baseline import gb, lr


def list_recordings(folder):
    recs = []
    for wav in sorted(Path(folder).glob("*.wav")):
        if parsed := parse_taal_name(wav.stem):
            recs.append(Recording(wav, parsed[0], parsed[1], "taal"))
        elif parsed := parse_circor_name(wav.stem):
            recs.append(Recording(wav, parsed[0], parsed[1], "circor", parsed[2]))
    return recs


def fit_models(train):
    y = (train.region == "base").astype(int).to_numpy()
    model_a = gb().fit(train[FEATURES].to_numpy(), y)
    ses, rel = add_relative_features(complete_sessions(train), FEATURES)
    model_s = lr().fit(np.nan_to_num(ses[rel].to_numpy()), (ses.region == "base").astype(int).to_numpy())
    return model_a, model_s, rel


def single_verdict(site, p_base, margin):
    point = SITE_TO_POINT[site].capitalize()
    if p_base is None or np.isnan(p_base):
        return "can't tell (no clear heartbeats)"
    if abs(p_base - 0.5) < margin:
        return "can't tell"
    predicted = "base" if p_base >= 0.5 else "apex"
    return f"consistent with {point}" if predicted == REGION[site] else f"this may not be {point}, re-record?"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("folder")
    ap.add_argument("--config", default="config.yaml")
    ap.add_argument("--train-features", default="circor_features_tcn.csv", help="file in results_dir")
    ap.add_argument("--out", default="phase4", help="subfolder of results_dir")
    args = ap.parse_args()
    cfg = load_config(args.config)
    res_dir = Path(cfg["results_dir"])
    out_dir = res_dir / args.out
    out_dir.mkdir(parents=True, exist_ok=True)
    margin, s_margin = cfg["single_margin"], cfg["session_margin"]

    train = pd.read_csv(res_dir / args.train_features, dtype={"patient": str})
    model_a, model_s, rel = fit_models(train)
    seg = TcnSegmenter(cfg["segmenter_model"])

    rows = []
    for rec in list_recordings(args.folder):
        x, sr = read_wav(rec.path)
        y = preprocess(x, sr, cfg["target_sr"], tuple(cfg["bandpass_hz"]), cfg["bandpass_order"])
        segs = seg.segment(x, sr)
        f = None if segs is None else recording_features(y, cfg["target_sr"], segs, cfg["min_beats"])
        row = dict(file=rec.path.name, subject=rec.subject, site=rec.site, point=SITE_TO_POINT[rec.site],
                   region=REGION[rec.site], sample_rate=sr, n_beats=0 if f is None else f["n_beats"])
        if f is not None:
            row.update({k: f[k] for k in FEATURES})
        rows.append(row)
    df = pd.DataFrame(rows)
    if df.empty:
        raise SystemExit(f"No recordings found in {args.folder}")
    for k in FEATURES:
        if k not in df:
            df[k] = np.nan

    ok = df.n_beats >= cfg["min_beats"]
    df["p_base"] = np.nan
    if ok.any():
        df.loc[ok, "p_base"] = model_a.predict_proba(df.loc[ok, FEATURES].to_numpy())[:, 1]
    df["verdict"] = [single_verdict(s, p, margin) for s, p in zip(df.site, df.p_base)]

    # Session check for people with all 4 points usable
    ses_rows = []
    usable = df[ok].rename(columns={"subject": "patient"})
    full = complete_sessions(usable)
    if len(full):
        full, _ = add_relative_features(full, FEATURES)
        full["p_base_session"] = model_s.predict_proba(np.nan_to_num(full[rel].to_numpy()))[:, 1]
        df = df.merge(full[["file", "p_base_session"]], on="file", how="left")
        for pid, g in full.groupby("patient"):
            p = g.groupby("site").p_base_session.mean()
            flags = [f"{SITE_TO_POINT[b]} and {SITE_TO_POINT[a]} may be swapped"
                     for b in BASE for a in APEX if p[a] - p[b] > s_margin]
            ses_rows.append(dict(
                subject=pid,
                top2_correct=set(p.sort_values(ascending=False).index[:2]) == set(BASE),
                pair_order_rate=float(np.mean([p[b] > p[a] for b in BASE for a in APEX])),
                message="; ".join(flags) if flags else "points look consistent",
                **{f"p_base_{SITE_TO_POINT[s]}": round(float(p[s]), 3) for s in SITES},
            ))
    sessions = pd.DataFrame(ses_rows)

    df.to_csv(out_dir / "predictions.csv", index=False)
    sessions.to_csv(out_dir / "sessions.csv", index=False)

    L = [f"Placement check on {args.folder}  (trained on {args.train_features})", "=" * 64]
    p = L.append
    p(f"{len(df)} recordings, {df.subject.nunique()} people; "
      f"{(~ok).sum()} without enough clear beats (shown as can't tell)")
    for r in df.itertuples():
        p(f"  {r.file:40s} beats {r.n_beats:3.0f}  P(base) {r.p_base:5.2f}  {r.verdict}")
    y = (df.region == "base").astype(int)
    if ok.sum() and y[ok].nunique() == 2:
        p("")
        p(f"Base vs apex, every usable recording:   bal.acc "
          f"{balanced_accuracy_score(y[ok], df.p_base[ok] >= 0.5):.3f}  (n={ok.sum()})")
        sure = ok & ((df.p_base - 0.5).abs() >= margin)
        if sure.sum() and y[sure].nunique() == 2:
            p(f"Only when sure (margin {margin}):        bal.acc "
              f"{balanced_accuracy_score(y[sure], df.p_base[sure] >= 0.5):.3f}  "
              f"(answers {sure.sum()}/{ok.sum()})")
    if len(sessions):
        p("")
        p(f"Sessions with all 4 points: {len(sessions)}")
        p(f"  top-2 = aortic+pulmonary {sessions.top2_correct.mean():.3f}   "
          f"base>apex pairs {sessions.pair_order_rate.mean():.3f}")
        for r in sessions.itertuples():
            p(f"  {r.subject:12s} {r.message}")
    text = "\n".join(L)
    (out_dir / "summary.txt").write_text(text, encoding="utf-8")
    print(text)


if __name__ == "__main__":
    main()
