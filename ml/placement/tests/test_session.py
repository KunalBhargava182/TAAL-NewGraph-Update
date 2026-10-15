import pandas as pd
import pytest

from placement.session import add_relative_features, complete_sessions, session_report


def probs(av, pv, tv, mv):
    return pd.DataFrame([[av, pv, tv, mv]], columns=["AV", "PV", "TV", "MV"], index=["p1"])


def test_perfect_session():
    r = session_report(probs(0.9, 0.8, 0.2, 0.1)).loc["p1"]
    assert r.top2_correct and r.pair_order_rate == 1.0


def test_swapped_session_is_caught():
    # Aortic and mitral recordings exchanged: only (PV, TV) stays in order
    r = session_report(probs(0.1, 0.8, 0.2, 0.9)).loc["p1"]
    assert not r.top2_correct
    assert r.pair_order_rate == pytest.approx(0.25)


def test_relative_features_remove_patient_offset():
    df = pd.DataFrame({
        "patient": ["a"] * 4 + ["b"] * 4,
        "site": ["AV", "PV", "TV", "MV"] * 2,
        "x": [3, 1, -1, -3, 13, 11, 9, 7],  # patient b = patient a + 10
    })
    out, cols = add_relative_features(df, ["x"])
    assert cols == ["rel_x"]
    assert list(out.rel_x[:4]) == list(out.rel_x[4:]) == [3, 1, -1, -3]


def test_complete_sessions_needs_all_four_sites():
    df = pd.DataFrame({"patient": ["a"] * 4 + ["b"] * 2, "site": ["AV", "PV", "TV", "MV", "AV", "TV"]})
    assert set(complete_sessions(df).patient) == {"a"}
