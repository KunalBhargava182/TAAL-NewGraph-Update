"""Phase 3 baseline on CirCor, always split by patient.

Run:  python -m placement.train_baseline --config config.yaml
Reads results/circor_features.csv (built by placement.dataset), writes
results/phase3/summary.txt and oof_predictions.csv.

Model A: base vs apex, one recording at a time (absolute features).
Model B: all 4 sites, one recording at a time.
Model S: base vs apex using features relative to the patient's own mean,
         for patients with all 4 sites (the session check).
"""
import argparse
from pathlib import Path

import numpy as np
import pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import balanced_accuracy_score, confusion_matrix
from sklearn.pipeline import make_pipeline
from sklearn.preprocessing import StandardScaler

from . import SITES
from .dataset import load_config, patient_folds
from .features import FEATURES
from .session import add_relative_features, complete_sessions, session_report, site_probs


def gb():
    return HistGradientBoostingClassifier(max_iter=200, learning_rate=0.05, max_leaf_nodes=15,
                                          class_weight="balanced", random_state=0)


def lr():
    return make_pipeline(StandardScaler(), LogisticRegression(max_iter=2000, class_weight="balanced"))


def oof_proba(df, feats, y, make_model, n_splits):
    """Out-of-fold class probabilities; every row is predicted by a model that
    never saw that patient."""
    X = df[feats].to_numpy()
    if not isinstance(make_model(), HistGradientBoostingClassifier):
        X = np.nan_to_num(X)
    proba = np.zeros((len(df), len(np.unique(y))))
    for tr, te in patient_folds(df, n_splits):
        m = make_model().fit(X[tr], y[tr])
        proba[te] = m.predict_proba(X[te])
    return proba


def coverage_table(y, p_base, margins=(0.0, 0.1, 0.2, 0.3)):
    """Abstain ("can't tell") when |P(base) - 0.5| < margin."""
    rows = []
    for m in margins:
        keep = np.abs(p_base - 0.5) >= m
        if keep.sum() and len(np.unique(y[keep])) == 2:
            pred = (p_base[keep] >= 0.5).astype(int)
            rows.append((m, keep.mean(), balanced_accuracy_score(y[keep], pred)))
    return rows


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--config", default="config.yaml")
    ap.add_argument("--features", default="circor_features.csv", help="file in results_dir")
    ap.add_argument("--out", default="phase3", help="subfolder of results_dir")
    args = ap.parse_args()
    cfg = load_config(args.config)
    k = cfg["n_folds"]
    res_dir = Path(cfg["results_dir"])
    out_dir = res_dir / args.out
    out_dir.mkdir(parents=True, exist_ok=True)

    df = pd.read_csv(res_dir / args.features, dtype={"patient": str})
    y_reg = (df.region == "base").astype(int).to_numpy()
    y_site = df.site.map({s: i for i, s in enumerate(SITES)}).to_numpy()

    L = []
    p = L.append
    p(f"Baseline: CirCor ({args.features}), 5-fold GroupKFold by patient")
    p("=" * 64)
    p(f"{len(df)} recordings, {df.patient.nunique()} patients")
    p("")

    # Model A
    pa_lr = oof_proba(df, FEATURES, y_reg, lr, k)[:, 1]
    pa_gb = oof_proba(df, FEATURES, y_reg, gb, k)[:, 1]
    df["p_base_A"] = pa_gb
    p("MODEL A  base vs apex, single recording (chance 0.50)")
    p(f"  logistic            bal.acc {balanced_accuracy_score(y_reg, pa_lr >= 0.5):.3f}")
    p(f"  gradient boosting   bal.acc {balanced_accuracy_score(y_reg, pa_gb >= 0.5):.3f}")
    cm = confusion_matrix(y_reg, pa_gb >= 0.5)
    p(f"  confusion rows=true [apex, base]: apex {cm[0].tolist()}  base {cm[1].tolist()}")
    p("  by murmur:")
    for m in ["Absent", "Present"]:
        mask = (df.murmur == m).to_numpy()
        p(f"    {m:8s} n={mask.sum():5d}  bal.acc {balanced_accuracy_score(y_reg[mask], pa_gb[mask] >= 0.5):.3f}")
    p("  by age group:")
    for a in ["Neonate", "Infant", "Child", "Adolescent"]:
        mask = (df.age == a).to_numpy()
        if mask.sum() >= 50:
            p(f"    {a:10s} n={mask.sum():5d}  bal.acc {balanced_accuracy_score(y_reg[mask], pa_gb[mask] >= 0.5):.3f}")
    p("  with \"can't tell\" (abstain when P(base) is near 0.5):")
    for m, cov, acc in coverage_table(y_reg, pa_gb):
        p(f"    margin {m:.1f}: answers {cov:6.1%} of recordings, bal.acc {acc:.3f}")
    p("")

    # Model B
    pb = oof_proba(df, FEATURES, y_site, gb, k)
    pred_b = pb.argmax(1)
    p("MODEL B  all 4 sites, single recording (chance 0.25)")
    p(f"  gradient boosting   bal.acc {balanced_accuracy_score(y_site, pred_b):.3f}")
    p("  confusion rows=true, cols=pred   " + " ".join(f"{s:>5s}" for s in SITES))
    for s, r in zip(SITES, confusion_matrix(y_site, pred_b)):
        p(f"    {s:30s} " + " ".join(f"{v:5d}" for v in r))
    p(f"  left/right within base (AV vs PV):  bal.acc "
      f"{balanced_accuracy_score(y_site[y_site < 2], pb[y_site < 2][:, :2].argmax(1)):.3f}  (chance 0.50)")
    p(f"  left/right within apex (TV vs MV):  bal.acc "
      f"{balanced_accuracy_score(y_site[y_site >= 2] - 2, pb[y_site >= 2][:, 2:].argmax(1)):.3f}  (chance 0.50)")
    p("")

    # Session model
    ses = complete_sessions(df)
    ses, rel = add_relative_features(ses, FEATURES)
    y_ses = (ses.region == "base").astype(int).to_numpy()
    ses["p_base_S"] = oof_proba(ses, rel, y_ses, lr, k)[:, 1]
    ses["p_base_S2S1"] = 1 / (1 + np.exp(-ses.rel_s2_minus_s1_db.to_numpy()))
    p(f"SESSION  {ses.patient.nunique()} patients with all 4 sites ({len(ses)} recordings)")
    p(f"  single recording, relative features (logistic)  bal.acc "
      f"{balanced_accuracy_score(y_ses, ses.p_base_S >= 0.5):.3f}")
    p(f"  same patients, Model A absolute features         bal.acc "
      f"{balanced_accuracy_score(y_ses, ses.p_base_A >= 0.5):.3f}")
    p("  whole-session checks:")
    p("    scorer                    top-2 = AV+PV (chance 0.167)   base>apex pairs (chance 0.50)")
    for col, name in [("p_base_S2S1", "S2/S1 rank only"), ("p_base_A", "Model A"), ("p_base_S", "Session model")]:
        r = session_report(site_probs(ses, col))
        p(f"    {name:24s}  {r.top2_correct.mean():12.3f}  {r.pair_order_rate.mean():30.3f}")
    r = session_report(site_probs(ses, "p_base_S"))
    murmur = ses.groupby("patient").murmur.first()
    p("  session model by murmur (top-2 / pairs):")
    for m in ["Absent", "Present"]:
        rr = r.loc[r.index.intersection(murmur.index[murmur == m])]
        p(f"    {m:8s} n={len(rr):4d}  {rr.top2_correct.mean():.3f} / {rr.pair_order_rate.mean():.3f}")
    p("")
    p("Notes: top-2 = AV+PV is the same as 'no base<->apex swap would look more")
    p("likely than the true labelling'. base>apex pairs = share of the 4")
    p("(base, apex) pairs a swap check would get right.")

    text = "\n".join(L)
    (out_dir / "summary.txt").write_text(text, encoding="utf-8")
    df.merge(ses[["file", "p_base_S"]], on="file", how="left").assign(
        **{f"p_{s}_B": pb[:, i] for i, s in enumerate(SITES)}
    ).drop(columns=FEATURES).to_csv(out_dir / "oof_predictions.csv", index=False)
    print(text)


if __name__ == "__main__":
    main()
