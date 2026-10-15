# Heart placement consistency check

Research code for checking whether a heart recording in `visualizertaal-app`
matches the point the user was asked to record (aortic, pulmonary, tricuspid,
mitral). It is a soft quality hint and never blocks a recording.

## Setup

```
cd ml/placement
pip install -e ".[dev]"
```

Edit `config.yaml` for local data paths (CirCor in `C:/circor` by default).

## Commands

| Command | What it does |
|---|---|
| `pytest` | Feature math, label mapping, patient-split tests |
| `python -m placement.dataset` | Builds `results/circor_features.csv` (one row per recording) |
| `python scripts/circor_step1_check.py C:\circor results/phase1` | Phase 1 go/no-go analysis |

## Rules

- **Preprocessing matches the app:** resample to 2,000 Hz with the same linear
  interpolation as `PcgFeatureExtractor.resample`, then a 4th-order 25–400 Hz
  Butterworth SOS run forward and backward (the existing `sosFilter`, twice).
  `test_resample_matches_app` checks the Python resampler against the Kotlin
  logic. Features use only gain-free ratios and shape measures, so they carry
  over from Littmann to TAAL. (`results/phase1/` used polyphase resampling;
  the app-matched pipeline gives 0.656 vs 0.644 top-vs-bottom, same session result.)
- **Always split by patient** (`dataset.patient_folds`), never by recording.
- TAAL inputs are the `_raw.wav` files, named `<personID>_<pointCode>_raw.wav`.

## Site codes

| CirCor | App `pointCode` | Region |
|---|---|---|
| AV | aortic | base |
| PV | pulmonary | base |
| TV | tricuspid | apex |
| MV | mitral | apex |

## Status

**Phase 1 (done):** `results/phase1/`. On a single recording, top vs bottom
reaches 0.644 balanced accuracy (weak). Within one patient, base sites have a
higher S2/S1 ratio than apex sites in 78% of patients. The session-level check
is the main path.

**Phase 2 (done):** package structure, preprocessing, features, dataset, tests.

**Next:** Phase 3 `train_baseline.py`, then `predict.py`, `train_cnn.py` and
`export_onnx.py` in later phases.
