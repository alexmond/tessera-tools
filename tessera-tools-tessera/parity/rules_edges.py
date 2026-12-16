"""Writes the core's verdicts of the format rules on small edge cases: the inputs the rules' definitions and edge
cases (rules.json) name, which the core's synthetic files do not hold.

Each case is a one-object CityJSON main file (or a GeoJSON file), written here, never a city build. The verdicts are
the core's `tessera.format.rules_check.verdicts`, the oracle, which assumes a schema-valid file: the cases carry only
the members their rule reads. Run from a checkout of the Tessera core at the pinned commit (with its `src` on
PYTHONPATH):

    python3 -P rules_edges.py > rules-edges.json

The Java test (RulesEdgesTest) runs its own rules on each case and compares the (rule id, object id) pairs.
"""
import json
import sys

from tessera.format.rules_check import verdicts


def city(attrs: dict, otype: str = "Building", geometry=None, oid: str = "o1") -> dict:
    obj = {"type": otype, "attributes": attrs}
    if geometry is not None:
        obj["geometry"] = geometry
    return {"type": "CityJSON", "version": "2.0", "+sources": {"S1": {"cite": "A book."}},
            "CityObjects": {oid: obj}, "vertices": []}


def temple(ground: str, basis=None, **kind) -> dict:
    a = {"kind": "temple", "temple": {"ground": ground, **kind}}
    if basis is not None:
        a["assessment"] = {"ground_setting": {"basis": basis}}
    return a


def terrain(ground) -> dict:
    a = {"kind": "terrain"}
    if ground is not None:
        a["assessment"] = {"ground": ground}
    return a


def solid(n_roles: int, geometry) -> dict:
    return {"kind": "portico", "solid_roles": ["base"] * n_roles}


def mix(*items) -> dict:
    return {"kind": "wall", "material_mix": list(items)}


def item(share, evidence="documented", basis="S1"):
    out = {"material": "tufa", "assessment": {}}
    if evidence is not None:
        out["assessment"]["evidence"] = evidence
    if basis is not None:
        out["assessment"]["basis"] = basis
    if share is not None:
        out["share"] = share
    return out


MS2 = [{"type": "MultiSolid", "lod": "2", "boundaries": [[], []]}]
CASES = {
    # ground-setting-basis: a plain prefix test on lowercase `hypothesis`, on a non-empty ground
    "gsb-hypothesised": city(temple("cut", "hypothesised terrace", cut_depth_m=0.0)),
    "gsb-capital": city(temple("cut", "Hypothesis: a terrace", cut_depth_m=0.0)),
    "gsb-a-hypothesis": city(temple("cut", "a hypothesis", cut_depth_m=0.0)),
    "gsb-empty-basis": city(temple("cut", "", cut_depth_m=0.0)),
    "gsb-no-setting": city(temple("cut", None, cut_depth_m=0.0)),
    "gsb-empty-ground": city(temple("", None)),
    "gsb-platform": city({"kind": "platform", "assessment": {"ground_setting": {"basis": "hypothesis"}}}),
    # ground-cut-buried: a cut is ground cut, a bed is ground bed; 0.05 holds; buried_by_design must be true
    "gcb-cut-deep": city(temple("cut", "hypothesis", cut_depth_m=0.4)),
    "gcb-cut-0.05": city(temple("cut", "hypothesis", cut_depth_m=0.05)),
    "gcb-cut-buried-false": city({**temple("cut", "hypothesis", cut_depth_m=0.4), "buried_by_design": False}),
    "gcb-cut-buried-true": city({**temple("cut", "hypothesis", cut_depth_m=0.4), "buried_by_design": True}),
    "gcb-depth-not-a-cut": city(temple("bed", "hypothesis", cut_depth_m=0.4)),
    "gcb-platform-bed": city({"kind": "platform", "platform": {"ground": "bed", "ground_depth_m": 0.3}}),
    "gcb-theatre-bed": city({"kind": "theatre", "theatre": {"ground": "bed", "ground_depth_m": 0.3},
                             "assessment": {"ground_setting": {"basis": "hypothesis"}}}),
    "gcb-theatre-cut-bed-depth": city({"kind": "theatre", "theatre": {"ground": "cut", "ground_depth_m": 0.3},
                                       "assessment": {"ground_setting": {"basis": "hypothesis"}}}),
    "gcb-sideways-cut-depth": city(temple("sideways", "hypothesis", cut_depth_m=0.4)),
    "gcb-sideways-bed-depth": city({"kind": "theatre", "theatre": {"ground": "sideways", "ground_depth_m": 0.3},
                                    "assessment": {"ground_setting": {"basis": "hypothesis"}}}),
    "gcb-no-ground-cut-depth": city({"kind": "temple", "temple": {"cut_depth_m": 0.4}}),
    "gcb-platform-cut": city({"kind": "platform", "platform": {"ground": "cut", "cut_depth_m": 0.3}}),
    "gcb-platform-cut-bed-depth": city({"kind": "platform", "platform": {"ground": "cut", "ground_depth_m": 0.3}}),
    "gcb-stadium-bed-cut-depth": city({"kind": "stadium", "stadium": {"ground": "bed", "cut_depth_m": 0.3},
                                       "assessment": {"ground_setting": {"basis": "hypothesis"}}}),
    # terrain-ground-evidence: every TINRelief states its ground; the evidence begins with the word
    "tge-no-attributes": {**city({}, "TINRelief"), "CityObjects": {"o1": {"type": "TINRelief"}}},
    "tge-no-facet": city(terrain(None), "TINRelief"),
    "tge-word-then-text": city(terrain({"source_kind": "survey", "evidence": "plausible, from a survey",
                                        "basis": "a survey"}), "TINRelief"),
    "tge-empty-source-kind": city(terrain({"source_kind": "", "evidence": "measured", "basis": "a survey"}),
                                  "TINRelief"),
    "tge-modern-measured": city(terrain({"source_kind": "modern_surface", "evidence": "measured",
                                         "basis": "today"}), "TINRelief"),
    "tge-modern-hypothesis-text": city(terrain({"source_kind": "modern_surface", "evidence": "hypothesis: today",
                                                "basis": "today"}), "TINRelief"),
    # solid-roles: the first geometry only; a MultiSolid has its solids, any other geometry one
    "sr-solid-two-roles": city(solid(2, None), geometry=[{"type": "Solid", "lod": "2", "boundaries": [[]]}]),
    "sr-composite-two-roles": city(solid(2, None), geometry=[{"type": "CompositeSolid", "lod": "2",
                                                               "boundaries": [[[]], [[]]]}]),
    "sr-multisurface-one-role": city(solid(1, None), geometry=[{"type": "MultiSurface", "lod": "2",
                                                                 "boundaries": []}]),
    "sr-second-geometry-ignored": city(solid(2, None), geometry=MS2 + [{"type": "Solid", "lod": "1",
                                                                         "boundaries": [[]]}]),
    "sr-first-multisolid-wrong": city(solid(1, None), geometry=MS2),
    "sr-no-geometry": city(solid(3, None)),
    "sr-parts-without-roles": city({"kind": "portico", "material_parts": {"base": {"material": "tufa",
                                    "assessment": {"evidence": "documented", "basis": "S1"}}}}),
    # material-evidence: a mix item needs a basis; its evidence only when given
    "me-mix-no-evidence": city(mix(item(None, evidence=None))),
    "me-mix-no-basis": city(mix(item(None, basis=None))),
    "me-mix-hypothesis": city(mix(item(None, evidence="hypothesis"))),
    "me-entry-without-material": city({"kind": "wall", "material_surfaces": {"face": {"assessment": {}}}}),
    "me-own-no-facet": city({"kind": "wall", "material": "tufa"}),
    # material-mix-shares: |sum - 1| <= 0.01 in doubles; null is left out
    "mms-0.995": city(mix(item(0.5), item(0.495))),
    "mms-0.5-0.49": city(mix(item(0.5), item(0.49))),
    "mms-null-and-given": city(mix(item(1.0), {**item(None), "share": None})),
    "mms-one-missing": city(mix(item(0.5), item(None))),
    # version-of-id: the site's id is the part before the first ~
    "voi-trailing-tilde": city({"kind": "building", "version_of": "house"}, oid="house~"),
    "voi-two-tildes": city({"kind": "building", "version_of": "house"}, oid="house~a~b"),
    "voi-site-with-tilde": city({"kind": "building", "version_of": "house~a"}, oid="house~a~b"),
    "voi-other": city({"kind": "building", "version_of": "house"}, oid="hut~1"),
    # dating-window-order and version-window-order: valid_to null is not a window
    "dwo-valid-to-null": city({"kind": "building", "valid_from": {"earliest": 10, "latest": 20},
                               "valid_to": None}),
    "dwo-equal": city({"kind": "building", "dating": {"earliest": 10, "latest": 10}}),
    "dwo-record": city({"kind": "wall", "material_mix": [{"material": "tufa", "assessment": {"evidence": "documented",
                        "basis": "S1"}, "dating": {"earliest": 30, "latest": 20}}]}),
    "vwo-ends-before": city({"kind": "building", "valid_from": {"earliest": 30, "latest": 40},
                             "valid_to": {"earliest": 10, "latest": 20}}),
    # sources-resolve: ASCII digits, a full match, P ids not checked, no register
    "sr-unknown": city({"kind": "building", "assessment": {"object": {"sources": ["S2", "P1", "ai", "S1"]}}}),
    "sr-id-at": city({"kind": "building", "assessment": {"object": {"sources": [{"id": "S9", "at": "p. 1"}]}}}),
    "sr-not-an-s-id": city({"kind": "building", "assessment": {"object": {"sources": ["S1x2", "s3", "S٣"]}}}),
    "sr-no-register": {**city({"kind": "building", "dating": {"earliest": 1, "latest": 2, "sources": ["S1"]}}),
                       "+sources": None},
    # height-decimals: shortest decimal form; a kind object's field inside it; ref_asl_m has no limit
    "hd-trailing-zeros": city({"kind": "building", "eave_height_m": 1.2500}),
    "hd-too-many": city({"kind": "building", "eave_height_m": 1.255}),
    "hd-ref-asl": city({"kind": "building", "ref_asl_m": 100.12345}),
    "hd-window-sill": city({"kind": "window", "window": {"sill_height_m": 0.1234}}),
    "hd-sill-outside-kind": city({"kind": "building", "sill_height_m": 0.1234}),
    # GeoJSON: the register is the root sources; a feature's id is its properties' id
    "geo-unknown": {"type": "FeatureCollection", "sources": {"S1": {"cite": "A book."}}, "features": [
        {"type": "Feature", "geometry": None, "properties": {"id": "f1", "kind": "building",
                                                            "dating": {"earliest": 1, "latest": 2,
                                                                       "sources": ["S1", "S7"]}}}]},
    "geo-plus-register-ignored": {"type": "FeatureCollection", "+sources": {"S7": {"cite": "A book."}}, "features": [
        {"type": "Feature", "geometry": None, "properties": {"id": "f1", "kind": "building",
                                                            "dating": {"earliest": 1, "latest": 2,
                                                                       "sources": ["S7"]}}}]},
}


def main() -> None:
    out = {"about": "The core's verdicts of the format rules on edge cases written by parity/rules_edges.py.",
           "cases": {}}
    for name, doc in CASES.items():
        if doc.get("+sources", 0) is None:
            del doc["+sources"]
        try:
            pairs = sorted(verdicts(doc))
            out["cases"][name] = {"doc": doc, "pairs": [list(p) for p in pairs]}
        except (Exception, SystemExit) as ex:  # the oracle refuses the case: record it, the Java test skips it
            out["cases"][name] = {"doc": doc, "stop": f"{type(ex).__name__}: {ex}"}
    json.dump(out, sys.stdout, indent=1, ensure_ascii=False)
    sys.stdout.write("\n")


if __name__ == "__main__":
    main()
