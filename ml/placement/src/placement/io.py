"""Load CirCor recordings (wav + tsv beat labels) and TAAL recordings (wav)."""
from dataclasses import dataclass
from pathlib import Path

import numpy as np
import pandas as pd
import soundfile as sf

from . import POINT_TO_SITE, SITES

# CirCor .tsv label codes
UNLABELLED, S1, SYSTOLE, S2, DIASTOLE = 0, 1, 2, 3, 4


@dataclass(frozen=True)
class Recording:
    path: Path
    subject: str        # CirCor patient ID or TAAL person ID
    site: str           # AV / PV / TV / MV
    source: str         # "circor" or "taal"
    index: int = 0      # CirCor repeat number (49748_AV_2 -> 2), else 0


def read_wav(path):
    """Return (mono float64 signal in [-1, 1], sample rate)."""
    x, sr = sf.read(str(path), dtype="float64", always_2d=True)
    return x[:, 0], int(sr)


def parse_circor_name(stem):
    """'13918_AV' -> ('13918', 'AV', 0); '49748_AV_2' -> ('49748', 'AV', 2).
    Returns None for sites we ignore (e.g. 'Phc')."""
    parts = stem.split("_")
    site = parts[1]
    if site not in SITES:
        return None
    return parts[0], site, int(parts[2]) if len(parts) > 2 else 0


def parse_taal_name(stem):
    """'p03_aortic_raw' -> ('p03', 'AV'). Only raw files are accepted."""
    parts = stem.split("_")
    if len(parts) < 3 or parts[-1] != "raw" or parts[-2] not in POINT_TO_SITE:
        return None
    return "_".join(parts[:-2]), POINT_TO_SITE[parts[-2]]


def list_circor(circor_dir):
    out = []
    for wav in sorted((Path(circor_dir) / "training_data").glob("*.wav")):
        parsed = parse_circor_name(wav.stem)
        if parsed and wav.with_suffix(".tsv").exists():
            pid, site, idx = parsed
            out.append(Recording(wav, pid, site, "circor", idx))
    return out


def list_taal(taal_dir):
    out = []
    for wav in sorted(Path(taal_dir).glob("*.wav")):
        parsed = parse_taal_name(wav.stem)
        if parsed:
            out.append(Recording(wav, parsed[0], parsed[1], "taal"))
    return out


def read_circor_segments(tsv_path):
    """DataFrame with start, end (seconds) and integer label."""
    df = pd.read_csv(tsv_path, sep="\t", header=None, names=["start", "end", "label"])
    df["label"] = df["label"].astype(int)
    return df


def read_circor_patients(circor_dir):
    """Patient table indexed by patient ID as a string."""
    df = pd.read_csv(Path(circor_dir) / "training_data.csv")
    df["Patient ID"] = df["Patient ID"].astype(str)
    return df.set_index("Patient ID")
