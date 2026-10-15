"""Phase 1 go/no-go: can CirCor heart sounds tell base (AV/PV) from apex (TV/MV)?

Usage: python circor_step1_check.py C:\\circor [out_dir]

Uses the CirCor .tsv beat labels (1=S1, 2=systole, 3=S2, 4=diastole).
Preprocessing matches the app: bandpass 25-400 Hz, resample to 2000 Hz.
All evaluation is split by patient (GroupKFold), never by recording.
"""
import sys
from math import gcd
from pathlib import Path

import numpy as np
import pandas as pd
from scipy.io import wavfile
from scipy.signal import butter, sosfiltfilt, resample_poly
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import balanced_accuracy_score, confusion_matrix
from sklearn.model_selection import GroupKFold
from sklearn.pipeline import make_pipeline
from sklearn.preprocessing import StandardScaler
import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt

TARGET_SR = 2000
SITES = ["AV", "PV", "TV", "MV"]
REGION = {"AV": "base", "PV": "base", "TV": "apex", "MV": "apex"}
EPS = 1e-12


def preprocess(x, sr):
    x = x.astype(np.float64)
    x -= x.mean()
    sos = butter(4, [25, 400], btype="band", fs=sr, output="sos")
    x = sosfiltfilt(sos, x)
    g = gcd(sr, TARGET_SR)
    return resample_poly(x, TARGET_SR // g, sr // g)


def seg_energy_db(x):
    return 10 * np.log10(np.mean(x**2) + EPS)


def centroid(x):
    if len(x) < 8:
        return np.nan
    w = np.hanning(len(x))
    mag = np.abs(np.fft.rfft(x * w))
    f = np.fft.rfftfreq(len(x), 1 / TARGET_SR)
    return float((f * mag).sum() / (mag.sum() + EPS))


def recording_features(wav_path, tsv_path):
    sr, x = wavfile.read(wav_path)
    if x.ndim > 1:
        x = x[:, 0]
    y = preprocess(x, sr)
    rec_db = seg_energy_db(y)
    segs = pd.read_csv(tsv_path, sep="\t", header=None, names=["start", "end", "label"])
    segs = segs[segs.label != 0].reset_index(drop=True)

    beats = []
    # A beat = S1, systole, S2, diastole in order.
    for i in range(len(segs) - 3):
        if list(segs.label.iloc[i : i + 4]) != [1, 2, 3, 4]:
            continue
        parts = []
        for _, r in segs.iloc[i : i + 4].iterrows():
            a, b = int(r.start * TARGET_SR), int(r.end * TARGET_SR)
            parts.append(y[a:b])
        if any(len(p) < 4 for p in parts):
            continue
        s1, sys_, s2, dia = parts
        beats.append(
            dict(
                s2_minus_s1_db=seg_energy_db(s2) - seg_energy_db(s1),
                s1_rel_db=seg_energy_db(s1) - rec_db,
                s2_rel_db=seg_energy_db(s2) - rec_db,
                s1_centroid=centroid(s1),
                s2_centroid=centroid(s2),
                s1_dur=len(s1) / TARGET_SR,
                s2_dur=len(s2) / TARGET_SR,
                sys_minus_dia_db=seg_energy_db(sys_) - seg_energy_db(dia),
            )
        )
    if len(beats) < 3:
        return None
    df = pd.DataFrame(beats)
    out = df.median().to_dict()
    out["n_beats"] = len(df)
    return out


def evaluate(X, y, groups, model, n_splits=5):
    pred = np.empty_like(y)
    for tr, te in GroupKFold(n_splits=n_splits).split(X, y, groups):
        m = model()
        m.fit(X[tr], y[tr])
        pred[te] = m.predict(X[te])
    return pred


def verdict(bacc):
    if bacc >= 0.70:
        return "GOOD signal (GO)"
    if bacc >= 0.60:
        return "WEAK signal"
    return "NO signal"


def main():
    root = Path(sys.argv[1])
    out_dir = Path(sys.argv[2]) if len(sys.argv) > 2 else Path("step1_results")
    out_dir.mkdir(parents=True, exist_ok=True)
    data_dir = root / "training_data"
    meta = pd.read_csv(root / "training_data.csv").set_index("Patient ID")

    rows, skipped = [], 0
    for wav in sorted(data_dir.glob("*.wav")):
        parts = wav.stem.split("_")
        pid, site = int(parts[0]), parts[1]
        if site not in SITES:
            continue
        tsv = wav.with_suffix(".tsv")
        if not tsv.exists():
            skipped += 1
            continue
        f = recording_features(wav, tsv)
        if f is None:
            skipped += 1
            continue
        f.update(
            file=wav.name,
            patient=pid,
            site=site,
            region=REGION[site],
            murmur=meta.loc[pid, "Murmur"] if pid in meta.index else "Unknown",
            age=meta.loc[pid, "Age"] if pid in meta.index else "Unknown",
        )
        rows.append(f)
    df = pd.DataFrame(rows)
    df.to_csv(out_dir / "features.csv", index=False)

    feats = ["s2_minus_s1_db", "s1_rel_db", "s2_rel_db", "s1_centroid", "s2_centroid",
             "s1_dur", "s2_dur", "sys_minus_dia_db"]
    X = df[feats].to_numpy()
    groups = df.patient.to_numpy()
    y_reg = (df.region == "base").astype(int).to_numpy()
    y_site = df.site.map({s: i for i, s in enumerate(SITES)}).to_numpy()

    lr = lambda: make_pipeline(StandardScaler(), LogisticRegression(max_iter=1000, class_weight="balanced"))
    gb = lambda: HistGradientBoostingClassifier(max_iter=200, learning_rate=0.05, class_weight="balanced")
    lr1 = lambda: LogisticRegression(class_weight="balanced")

    res = {}
    res["reg_s2s1_only"] = evaluate(df[["s2_minus_s1_db"]].to_numpy(), y_reg, groups, lr1)
    res["reg_lr"] = evaluate(np.nan_to_num(X), y_reg, groups, lr)
    res["reg_gb"] = evaluate(X, y_reg, groups, gb)
    res["site_gb"] = evaluate(X, y_site, groups, gb)

    L = []
    p = L.append
    p("CirCor Phase 1 go/no-go: placement from heart sounds")
    p("=" * 60)
    p(f"Recordings used: {len(df)}  (skipped {skipped}: no tsv or <3 full beats)")
    p(f"Patients: {df.patient.nunique()}   Beats per recording (median): {df.n_beats.median():.0f}")
    p(f"Per site: {df.site.value_counts().reindex(SITES).to_dict()}")
    p("Split: 5-fold GroupKFold by patient. Chance = 0.50 (2-class), 0.25 (4-class).")
    p("")
    p("Median S2-minus-S1 loudness (dB) per site (positive = S2 louder):")
    for s in SITES:
        v = df.loc[df.site == s, "s2_minus_s1_db"]
        p(f"  {s}: median {v.median():+.2f} dB  (IQR {v.quantile(.25):+.2f} to {v.quantile(.75):+.2f})")
    p("")
    p("TOP (AV+PV) vs BOTTOM (TV+MV), balanced accuracy:")
    for k, name in [("reg_s2s1_only", "S2/S1 ratio alone (logistic)"),
                    ("reg_lr", "all 8 features (logistic)"),
                    ("reg_gb", "all 8 features (gradient boosting)")]:
        p(f"  {name:38s} {balanced_accuracy_score(y_reg, res[k]):.3f}")
    best_reg = max(balanced_accuracy_score(y_reg, res[k]) for k in ["reg_s2s1_only", "reg_lr", "reg_gb"])
    p(f"  --> Top vs bottom: {verdict(best_reg)}  (best {best_reg:.3f})")
    p("")
    cm = confusion_matrix(y_reg, res["reg_gb"])
    p("Confusion (gradient boosting), rows=true, cols=pred [apex, base]:")
    p(f"  apex {cm[0].tolist()}\n  base {cm[1].tolist()}")
    p("")
    p("By murmur status (gradient boosting, top vs bottom):")
    for m in ["Absent", "Present", "Unknown"]:
        mask = (df.murmur == m).to_numpy()
        if mask.sum() > 20:
            p(f"  {m:8s} n={mask.sum():5d}  bal.acc {balanced_accuracy_score(y_reg[mask], res['reg_gb'][mask]):.3f}")
    p("")
    p(f"ALL 4 SITES (gradient boosting), balanced accuracy: {balanced_accuracy_score(y_site, res['site_gb']):.3f}")
    cm4 = confusion_matrix(y_site, res["site_gb"])
    p("  rows=true, cols=pred  " + " ".join(f"{s:>5s}" for s in SITES))
    for s, r in zip(SITES, cm4):
        p(f"  {s:21s} " + " ".join(f"{v:5d}" for v in r))
    p("")
    # Session-level: within a patient with all 4 sites, rank by S2-S1.
    sess = df.groupby(["patient", "site"]).s2_minus_s1_db.median().unstack()
    sess = sess.dropna(subset=SITES)
    top2 = sess.apply(lambda r: set(r.sort_values(ascending=False).index[:2]), axis=1)
    exact = (top2 == {"AV", "PV"}).mean()
    base_mean = sess[["AV", "PV"]].mean(axis=1)
    apex_mean = sess[["TV", "MV"]].mean(axis=1)
    p(f"SESSION check ({len(sess)} patients with all 4 sites), ranking by S2-S1:")
    p(f"  AV+PV are exactly the top 2:          {exact:.3f}  (chance 0.167)")
    p(f"  mean(base) > mean(apex) S2-S1:        {(base_mean > apex_mean).mean():.3f}  (chance 0.50)")

    text = "\n".join(L)
    (out_dir / "summary.txt").write_text(text, encoding="utf-8")
    print(text)

    colors = {"AV": "#1f77b4", "PV": "#6baed6", "TV": "#d62728", "MV": "#fc9272"}
    fig, ax = plt.subplots(figsize=(7, 4))
    bins = np.linspace(-20, 20, 61)
    for s in SITES:
        ax.hist(df.loc[df.site == s, "s2_minus_s1_db"].clip(-20, 20), bins=bins,
                histtype="step", lw=1.6, color=colors[s], label=s, density=True)
    ax.axvline(0, color="grey", lw=0.8)
    ax.set_xlabel("S2 minus S1 loudness per recording (dB)")
    ax.set_ylabel("density")
    ax.set_title("Base (AV/PV) vs apex (TV/MV): S2/S1 ratio")
    ax.legend()
    fig.tight_layout()
    fig.savefig(out_dir / "s2_vs_s1.png", dpi=130)

    fig, axs = plt.subplots(1, 2, figsize=(9, 4), sharey=True)
    for ax, col in zip(axs, ["s1_centroid", "s2_centroid"]):
        ax.boxplot([df.loc[df.site == s, col].dropna() for s in SITES], showfliers=False)
        ax.set_xticks(range(1, 5), SITES)
        ax.set_title(col.replace("_", " "))
        ax.set_ylabel("Hz")
    fig.tight_layout()
    fig.savefig(out_dir / "centroid.png", dpi=130)


if __name__ == "__main__":
    main()
