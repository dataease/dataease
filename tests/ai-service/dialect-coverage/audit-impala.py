"""Check the topic crosswalk against a local Apache Impala 4.5.0 source tree."""

import argparse
import ast
import csv
import re
import xml.etree.ElementTree as ET
from pathlib import Path


def scalar_signatures(source):
    registry = ast.parse(source.read_text())
    for statement in registry.body:
        if isinstance(statement, ast.Assign) and statement.targets[0].id == "visible_functions":
            signatures = set()
            for row in statement.value.elts:
                aliases, result, args = map(ast.literal_eval, row.elts[:3])
                for name in aliases:
                    signatures.add(f"{name.upper()}({', '.join(args)}) → {result}")
            return signatures
    raise ValueError(f"No visible_functions in {source}")


def check(source):
    here = Path(__file__).resolve().parent
    table = here / "impala-4.5.0.tsv"
    topics = here.parents[2] / "core/core-backend/src/main/resources/ai/prompts/dialects/impala/topics"
    with table.open() as stream:
        rows = list(csv.DictReader(stream, delimiter="\t"))

    def entries(kind, field="entry"):
        return {r[field] for r in rows if r["kind"] == kind}

    scalars = scalar_signatures(source / "common/function-registry/impala_functions.py")
    assert scalars == entries("scalar", "variant_or_boundary"), "Scalar signature or alias mismatch"

    catalog = (source / "fe/src/main/java/org/apache/impala/catalog/BuiltinsDb.java").read_text()
    declared = set(re.findall(r'create(?:Analytic|Rewritten|Unsupported)?Builtin\(\s*db,\s*"(\w+)"', catalog))
    private = {"first_value_ignore_nulls", "first_value_rewrite", "last_value_ignore_nulls"}
    assert {n.upper() for n in declared - private} == entries("aggregate/window"), "Aggregate/window names"
    assert {n.upper() for n in private} <= entries("outside"), "Window rewrites"

    docs = source / "docs/topics"
    geo = ET.parse(docs / "impala_geospatial_functions.xml")
    ref = {
        " ".join("".join(element.itertext()).split())
        for element in geo.findall(".//dlentry/dt")
    }
    assert ref == {form.split(" → ")[0] for form in entries("ESRI signature", "variant_or_boundary")}, "ESRI overloads"

    function_docs = [
        "math", "string", "bit", "conditional", "conversion", "datetime", "misc", "ai",
    ]
    documented = set()
    for name in function_docs:
        page = ET.parse(docs / f"impala_{name}_functions.xml")
        for element in page.findall(".//dlentry/dt"):
            documented.add(" ".join("".join(element.itertext()).split()))
    missing_forms = documented - entries("manual form", "variant_or_boundary")
    assert not missing_forms, sorted(missing_forms)

    mapped = {r["topic"] for r in rows if r["kind"] != "outside"}
    assert mapped == {p.stem for p in topics.glob("*.md")}, "Missing topic or unreferenced article"
    cited = {r["source_at_4.5.0"].split("#")[0] for r in rows}
    broken = sorted(p for p in cited if not (source / p).is_file())
    assert not broken, broken
    manual = ET.parse(source / "docs/impala.ditamap")
    sql = manual.find(".//*[@href='topics/impala_langref_sql.xml']")
    children = {f"docs/{child.attrib['href']}" for child in sql.iter("topicref") if child is not sql}
    assert children <= cited, sorted(children - cited)
    print(f"{len(scalars)} public scalar signatures, {len(declared - private)} aggregate/window names, "
          f"{len(ref)} ESRI manual signatures, {len(documented)} scalar manual forms, "
          f"{len(children)} statement/option pages, {len(mapped)} topics and {len(rows)} crosswalk rows")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="Root of the unpacked Apache Impala 4.5.0 source")
    check(parser.parse_args().source)
