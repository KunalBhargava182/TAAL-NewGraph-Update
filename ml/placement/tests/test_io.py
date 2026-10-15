from placement import POINT_TO_SITE, REGION, SITE_TO_POINT
from placement.io import parse_circor_name, parse_taal_name


def test_site_point_mapping_round_trips():
    assert SITE_TO_POINT == {"AV": "aortic", "PV": "pulmonary", "TV": "tricuspid", "MV": "mitral"}
    assert all(POINT_TO_SITE[p] == s for s, p in SITE_TO_POINT.items())


def test_regions():
    assert {s for s, r in REGION.items() if r == "base"} == {"AV", "PV"}
    assert {s for s, r in REGION.items() if r == "apex"} == {"TV", "MV"}


def test_parse_circor_name():
    assert parse_circor_name("13918_AV") == ("13918", "AV", 0)
    assert parse_circor_name("49748_MV_2") == ("49748", "MV", 2)
    assert parse_circor_name("50001_Phc") is None


def test_parse_taal_name():
    assert parse_taal_name("p03_aortic_raw") == ("p03", "AV")
    assert parse_taal_name("anna_k_tricuspid_raw") == ("anna_k", "TV")
    assert parse_taal_name("p03_aortic_filtered") is None
    assert parse_taal_name("p03_lung_raw") is None
