"""Session-level checks: compare one person's 4 recordings with each other.

A session is one patient (or one TAAL user) with recordings at all 4 points.
Comparing inside a session cancels out body size, chest wall and stethoscope
pressure, which swamp the base/apex difference between people.
"""
import numpy as np
import pandas as pd

from . import REGION, SITES

BASE = [s for s in SITES if REGION[s] == "base"]
APEX = [s for s in SITES if REGION[s] == "apex"]


def complete_sessions(df, group="patient"):
    """Rows of patients who have all 4 sites."""
    n_sites = df.groupby(group).site.transform("nunique")
    return df[n_sites == len(SITES)].copy()


def add_relative_features(df, feats, group="patient"):
    """Feature minus the patient's mean over all their recordings.
    Uses no labels, so it is valid at inference (the app has the whole session)."""
    out = df.copy()
    means = df.groupby(group)[feats].transform("mean")
    for f in feats:
        out[f"rel_{f}"] = df[f] - means[f]
    return out, [f"rel_{f}" for f in feats]


def site_probs(df, prob_col="p_base", group="patient"):
    """Mean P(base) per patient and site -> DataFrame (patients x SITES)."""
    return df.groupby([group, "site"])[prob_col].mean().unstack()[SITES]


def session_report(probs):
    """For each patient (row of site_probs):
    top2_correct    - the 2 highest P(base) sites are exactly AV and PV. Same as
                      "the true labelling beats every single base<->apex swap".
    pair_order_rate - fraction of the 4 (base, apex) pairs where the base point
                      scores higher. Chance 0.5. A swap of points b and a is
                      flagged exactly when that pair is ordered wrongly.
    """
    rows = []
    for pid, p in probs.iterrows():
        rows.append(
            dict(
                patient=pid,
                top2_correct=set(p.sort_values(ascending=False).index[:2]) == set(BASE),
                pair_order_rate=float(np.mean([p[b] > p[a] for b in BASE for a in APEX])),
            )
        )
    return pd.DataFrame(rows).set_index("patient")
