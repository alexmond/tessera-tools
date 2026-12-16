"""Expected results of the core's F4 tree rule (tessera.format.tree.problems) on the format030 test files.

Run with the core's src on PYTHONPATH, at the core commit the table should come from:

    python3 expected_tree.py <format030 folder> <kinds out> > expected-tree.json

It writes the kinds table tree.problems reads (every kind with a cityjson_type) to <kinds out>, to compare with the
`tree` block of the pinned format.json, and prints one case per
test file and per mutation. Files without a CityObjects object are left out. A mutation is a list of operations applied to the plain form of its base file, in order:
["move", oid, parent or null] (the core test's _move) and ["type", oid, type]. The Java test applies the same operations.
"""
import copy
import json
import sys
from pathlib import Path

from tessera.format import assessment, tree

from expected_objects import plain

FIELDS = ("cityjson_type", "parent_types", "group_with", "parent_kinds")


def kinds_table() -> dict:
    ks = assessment.kinds(assessment.load())
    return {n: {f: k[f] for f in FIELDS if f in k} for n, k in ks.items() if k.get("cityjson_type")}


def move(d, oid, new_parent):
    co = d["CityObjects"]
    for p in co[oid].get("parents", []):
        if p in co and oid in co[p].get("children", []):
            co[p]["children"].remove(oid)
    if new_parent:
        co[oid]["parents"] = [new_parent]
        co[new_parent].setdefault("children", []).append(oid)
    else:
        co[oid].pop("parents", None)


def apply(doc, ops):
    d = copy.deepcopy(doc)
    for op in ops:
        if op[0] == "move":
            move(d, op[1], op[2])
        else:
            d["CityObjects"][op[1]]["type"] = op[2]
    return d


def case(name, doc, ops) -> dict:
    """One case; a file the core's rule cannot read (it raises) is recorded with the error, not its problems."""
    try:
        return {"file": name, "ops": ops, "problems": tree.problems(apply(doc, ops))}
    except (KeyError, TypeError, AttributeError) as ex:
        return {"file": name, "ops": ops, "error": f"{type(ex).__name__}: {ex}"}


def main() -> None:
    folder, kinds_out = Path(sys.argv[1]), Path(sys.argv[2])
    table = kinds_table()
    kinds_out.write_text(json.dumps(table, indent=1) + "\n")
    types = sorted({t for k in table.values() for t in ([k["cityjson_type"]] if k["cityjson_type"] != "by_parent"
                                                         else list(k["parent_types"]))})
    cases = []
    bases = {}
    for f in sorted(folder.glob("*.city.json")) + sorted((folder / "c2").glob("*.city.json")):
        bases[str(f.relative_to(folder))] = plain(json.loads(f.read_text()))
    for f in sorted((folder / "pairs").glob("*.030.json")):
        bases[str(f.relative_to(folder))] = json.loads(f.read_text())["doc"]
    bases = {n: d for n, d in bases.items() if isinstance(d.get("CityObjects"), dict)}
    for name, doc in bases.items():
        cases.append(case(name, doc, []))
    # the core test's group-mate case: the mosaic taken out of its building and typed as an outside one
    cases.append(case("pairs/seed.030.json", bases["pairs/seed.030.json"],
                      [["move", "mosaic-demo-house", None], ["type", "mosaic-demo-house", "OtherConstruction"]]))
    for name in ("pairs/seed.030.json", "c2/demo.city.json", "k09-group-road-and-mosaic.city.json",
                 "i43-passage-typed-othercon.city.json", "i42-exedra-typed-building.city.json"):
        doc = bases[name]
        ids = list(doc["CityObjects"])
        for oid in ids:
            for target in [None] + [p for p in ids if p != oid]:
                ops = [["move", oid, target]]
                cases.append(case(name, doc, ops))
            for t in types:
                if t != doc["CityObjects"][oid]["type"]:
                    ops = [["type", oid, t]]
                    cases.append(case(name, doc, ops))
    json.dump(cases, sys.stdout, indent=0)
    print()


if __name__ == "__main__":
    main()
