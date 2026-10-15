import pandas as pd

from placement.dataset import patient_folds


def test_patient_folds_never_leak_a_patient():
    df = pd.DataFrame({
        "patient": [str(p) for p in range(20) for _ in range(4)],
        "site": ["AV", "PV", "TV", "MV"] * 20,
    })
    seen_test = set()
    for tr, te in patient_folds(df, n_splits=5):
        train_p, test_p = set(df.patient.iloc[tr]), set(df.patient.iloc[te])
        assert not train_p & test_p
        seen_test |= test_p
    assert seen_test == set(df.patient)
