"""TAAL heart placement consistency check."""

# CirCor site code -> visualizertaal-app HeartPoints pointCode
SITE_TO_POINT = {"AV": "aortic", "PV": "pulmonary", "TV": "tricuspid", "MV": "mitral"}
POINT_TO_SITE = {v: k for k, v in SITE_TO_POINT.items()}
SITES = ["AV", "PV", "TV", "MV"]
REGION = {"AV": "base", "PV": "base", "TV": "apex", "MV": "apex"}
