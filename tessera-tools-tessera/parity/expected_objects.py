"""Writes the core's F1, F2 and F5 verdicts for the synthetic 0.3.0 files: which objects the core's JSON Schema check names.

It also writes expected-counts.json beside the files: how many messages the core gives each object.

Run from a checkout of the Tessera core at the pinned commit (with its `src` on PYTHONPATH):

    python3 expected_objects.py <format030 folder> > expected-objects.json

Each CityJSON file is read in its plain form (no '+' on attributes; root members, the register `+sources` among them,
and `extensions` as they are), the form the schema checks. The pairs are read as they are. It also writes broken copies of the GeoJSON pair (geo-broken/), so that
the GeoJSON schema and the plan-twin rule each have failing cases. The Java test compares its own object ids with these.
format.json is not written here: it is the core's own write_format_json output, pinned by sha256.
"""
import json
import sys
from pathlib import Path

from jsonschema import Draft202012Validator

from tessera.format import assessment, load_modules
from tessera.format.loader import EXTENSION_URL
from tessera.format.validator import schema_errors, twin_errors


def plain(doc: dict) -> dict:
    out = dict(doc)
    for o in out.get("CityObjects", {}).values():
        if "attributes" in o:
            o["attributes"] = {(k[1:] if k.startswith("+") else k): v for k, v in o["attributes"].items()}
    return out


def broken(geo: dict) -> dict:
    """Broken copies of the GeoJSON pair, each wrong in one place."""
    def at(doc, i):
        return doc["features"][i]["properties"]
    cases = {}

    def case(name, change):
        doc = json.loads(json.dumps(geo))
        change(doc)
        cases[name] = doc
    case("height-negative", lambda d: at(d, 0).update(height_m=-6.0))
    case("no-id", lambda d: (at(d, 2).pop("id"), at(d, 2).update(width_m=-1)))
    case("twin-dangling", lambda d: at(d, 3).update(corridor_of="nowhere"))
    case("twin-wrong-kind", lambda d: at(d, 3).update(corridor_of="demo-house"))
    case("twin-bad-as-source", lambda d: at(d, 3).update(width_m=-1))
    case("outline-bad-as-source", lambda d: at(d, 1).update(height_m=-6.0))
    # Each kind of anyOf in the schemas, failed: the core gives one message for each.
    def sources(value):
        return lambda d: at(d, 0)["dating"].update(sources=value)
    case("anyof-source-pattern", sources(["X1"]))
    case("anyof-source-missing-at", sources([{"id": "S0"}]))
    case("anyof-source-extra", sources([{"id": "S0", "at": "p. 1", "x": 1}]))
    case("anyof-source-deep", sources([{"id": "Q", "at": ""}]))
    case("anyof-source-two-items", sources(["X1", {"id": "S0"}]))
    case("anyof-source-number", sources([7]))
    case("anyof-dating-no-basis", lambda d: at(d, 0)["dating"].pop("latest"))
    case("anyof-dating-and-source", lambda d: (at(d, 0)["dating"].pop("latest"),
                                               at(d, 0)["dating"].update(sources=["X1"])))
    case("not-anyof-corridor", lambda d: at(d, 3).update(approach_road="demo-street"))
    # Keywords where jsonschema may give one message per keyword and NetworkNT one per
    # name: several names wrong on one object.
    case("extra-several", lambda d: at(d, 0).update(extra_one=1, extra_two="x", extra_three=[]))
    case("extra-several-nested", lambda d: at(d, 0)["dating"].update(extra_one=1, extra_two=2))
    case("required-several", lambda d: (at(d, 0).pop("name"), at(d, 0).pop("kind"), at(d, 0).pop("model")))
    case("property-names-several", lambda d: at(d, 2)["assessment"].update(bogus_one={}, bogus_two={}))
    case("dependent-required-both", lambda d: at(d, 2)["assessment"].update(
        ground={"source_kind": "schematic"}))
    return cases


def broken_city(city: dict) -> dict:
    """Broken copies of a plain CityJSON file, each wrong in one object."""
    def attrs(doc):
        return doc["CityObjects"]["demo-house"]["attributes"]
    cases = {}

    def case(name, change):
        doc = json.loads(json.dumps(city))
        change(doc)
        cases[name] = doc
    case("extra-several", lambda d: attrs(d).update(extra_one=1, extra_two="x", extra_three=[]))
    case("extra-several-nested", lambda d: attrs(d)["dating"].update(extra_one=1, extra_two=2))
    case("required-several", lambda d: (attrs(d).pop("name"), attrs(d).pop("kind")))
    case("property-names-several", lambda d: attrs(d)["assessment"].update(bogus_one={}, bogus_two={}))
    # Root members: the core keys a finding outside the objects by its path, or (root).
    case("root-plain-sources", lambda d: d.update(sources={"S1": {"cite": "A book."}}))
    case("root-register-bad-id", lambda d: d.update({"+sources": {"X1": {"cite": "A book."}}}))
    case("root-register-no-cite", lambda d: d.update({"+sources": {"S1": {"title": "A book"}}}))
    case("root-extension-version", lambda d: d.update(extensions={"tessera": {"url": "u", "version": "0.2.0"}}))
    case("root-metadata-not-object", lambda d: d.update(metadata=[]))
    case("root-unknown-member", lambda d: d.update(bogus=1))
    return cases


def main(folder: str) -> None:
    ms = load_modules()
    v = {e: Draft202012Validator(assessment.build_encoding_schema(ms, e)) for e in ("cityjson", "geojson")}
    root = Path(folder)
    out = {}
    counts = {}

    def record(key, errs):
        out[key] = sorted(errs)
        counts[key] = {oid: len(msgs) for oid, msgs in sorted(errs.items())}

    def record_twins(key, errs):
        out[key] = sorted(errs)
        counts[key] = {oid: len(msgs) for oid, msgs in sorted(errs.items())}

    for f in sorted(root.glob("*.city.json")):
        record(f.name, schema_errors(v["cityjson"], plain(json.loads(f.read_text()))))
    (root / "city-broken").mkdir(exist_ok=True)
    seed_city = plain(json.loads((root / "c2" / "demo.city.json").read_text()))
    # A main file names its Extensions (required since core b10870ce); c2 predates that.
    seed_city.setdefault("extensions", {"tessera": {"url": EXTENSION_URL, "version": "0.3.0"}})
    for name, doc in broken_city(seed_city).items():
        (root / "city-broken" / f"{name}.city.json").write_text(json.dumps(doc, indent=1) + "\n")
        record("city-broken/" + name + ".city.json", schema_errors(v["cityjson"], doc))
    for f in sorted((root / "pairs").glob("*.030.json")):
        doc = json.loads(f.read_text())["doc"]
        enc = "geojson" if doc.get("type") == "FeatureCollection" else "cityjson"
        record("pairs/" + f.name, schema_errors(v[enc], doc))
    twins = assessment.twins(ms)
    (root / "geo-broken").mkdir(exist_ok=True)
    geo = json.loads((root / "pairs" / "twins.030.json").read_text())["doc"]
    for name, doc in broken(geo).items():
        (root / "geo-broken" / f"{name}.geojson").write_text(json.dumps(doc, indent=1) + "\n")
        record("geo-broken/" + name + ".geojson", schema_errors(v["geojson"], doc))
        record_twins("twins:geo-broken/" + name + ".geojson", twin_errors(v["geojson"], doc, twins))
    (root / "expected-counts.json").write_text(json.dumps(counts, indent=1, sort_keys=True) + "\n")
    json.dump(out, sys.stdout, indent=1, sort_keys=True)
    print()


if __name__ == "__main__":
    main(sys.argv[1])
