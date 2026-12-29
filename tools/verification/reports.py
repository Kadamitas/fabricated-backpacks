"""Cross-check source declarations and the actual JUnit listener, XML and GameTest results."""
from collections import Counter
from datetime import datetime, timezone
from pathlib import Path
import re
import time
import xml.etree.ElementTree as ET

from .files import positive_pid, read_fresh, read_object, require, sha256

MOD_TEST_PREFIX = "fabricated_backpacks_tests:"


def test_cases(path: Path, started: float) -> list[ET.Element]:
    data = read_fresh(path, started)
    require(b"<!DOCTYPE" not in data.upper() and b"<!ENTITY" not in data.upper(), f"XML declarations are not allowed in reports: {path}")
    root = ET.fromstring(data)
    require(root.tag in ("testsuite", "testsuites"), f"Unexpected XML test-report root: {path}")
    cases = list(root.iter("testcase"))
    require(bool(cases), f"No tests discovered in {path}")
    for element in root.iter():
        require(element.tag not in ("failure", "error", "skipped"), f"Unsuccessful or skipped test in {path.name}: {element.attrib}")
        if element.tag not in ("testsuite", "testsuites"):
            continue
        for attribute in ("tests", "failures", "errors", "skipped", "disabled"):
            if attribute not in element.attrib:
                continue
            value = element.attrib[attribute]
            require(re.fullmatch(r"\d+", value) is not None, f"Invalid suite {attribute} count in {path.name}")
            if attribute == "tests":
                require(int(value) == len(list(element.iter("testcase"))), f"Suite discovery count mismatch in {path.name}")
            else:
                require(int(value) == 0, f"Suite reports {attribute}={value} in {path.name}")
        if "timestamp" in element.attrib:
            timestamp = datetime.fromisoformat(element.attrib["timestamp"].replace("Z", "+00:00"))
            if timestamp.tzinfo is None:
                timestamp = timestamp.replace(tzinfo=timezone.utc)
            require(timestamp.timestamp() >= started, f"Suite execution predates this verification run: {path.name}")
    require(all(case.attrib.get("name", "").strip() for case in cases), f"Unnamed test case in {path.name}")
    return cases


def java_declarations(path: Path) -> str:
    source = path.read_text(encoding="utf-8")
    return re.sub(r'"""[\s\S]*?"""|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|//[^\n]*|/\*[\s\S]*?\*/',
                  lambda match: re.sub(r"[^\n]", " ", match.group()), source)


def closing_delimiter(source: str, start: int, opening: str, closing: str) -> int:
    depth = 0
    for index in range(start, len(source)):
        if source[index] == opening:
            depth += 1
        elif source[index] == closing:
            depth -= 1
            if depth == 0:
                return index
    raise ValueError("Unbalanced Java declaration; update the discovery audit")


def expected_unit_methods(root: Path) -> set[tuple[str, str]]:
    """Read declaration identities, not display names; unsupported/overloaded forms fail closed."""
    methods = set()
    for path in (root / "src/test/java").rglob("*.java"):
        source = java_declarations(path)
        annotations = list(re.finditer(r"@(?:[\w.]+\.)?(?:Test|TestFactory|ParameterizedTest|RepeatedTest|TestTemplate)\b", source))
        if not annotations:
            continue
        package = re.search(r"\bpackage\s+([\w.]+)\s*;", source)
        require(package is not None, f"Unit test has no package: {path}")
        classes = []
        for match in re.finditer(r"\b(?:class|interface|record|enum)\s+([\w$]+)[^;{}]*\{", source):
            opening = match.end() - 1
            classes.append((opening, closing_delimiter(source, opening, "{", "}"), match.group(1)))
        for annotation in annotations:
            cursor = annotation.end()
            while True:
                while cursor < len(source) and source[cursor].isspace():
                    cursor += 1
                if cursor < len(source) and source[cursor] == "(":
                    cursor = closing_delimiter(source, cursor, "(", ")") + 1
                    continue
                extra = re.match(r"@[\w.]+", source[cursor:])
                if extra:
                    cursor += extra.end()
                    continue
                break
            declaration = re.match(r"([^;{}=]*?)\b([\w$]+)\s*\(", source[cursor:])
            require(declaration is not None and declaration.group(1).strip(),
                    f"Unrecognized unit-test method in {path}; update the discovery audit")
            enclosing = [name for opening, closing, name in classes if opening < annotation.start() < closing]
            require(bool(enclosing), f"Unit-test method has no declaring class in {path}")
            identity = (package.group(1) + "." + "$".join(enclosing), declaration.group(2))
            require(identity not in methods, f"Duplicate/overloaded unit-test method is not supported by the discovery audit: {identity}")
            methods.add(identity)
    require(bool(methods), "No unit-test declarations found")
    return methods


def audit_unit_execution(root: Path, expected: set, cases: list[ET.Element], started: float) -> dict:
    path = root / "build/test-results/test/unit-execution.json"
    record = read_object(path, started)
    require(record.get("schema") == 1 and record.get("complete") is True, "Incomplete JUnit execution identities")
    pid = positive_pid(record.get("pid"), "JUnit execution")
    first, last = record.get("started_at"), record.get("finished_at")
    require(type(first) is int and type(last) is int and int(started * 1000) <= first <= last <= int(time.time() * 1000),
            "JUnit execution identities predate the run or have invalid timestamps")
    require(record.get("problems") == [], "JUnit listener recorded unsuccessful or unfinished execution")
    methods, tests = record.get("methods"), record.get("tests")
    require(isinstance(methods, list) and bool(methods) and isinstance(tests, list) and bool(tests),
            "Missing JUnit method/leaf execution identities")

    def identity(value: object) -> tuple[str, str]:
        require(isinstance(value, dict), "Malformed JUnit execution identity")
        name, method = value.get("class_name"), value.get("method_name")
        require(isinstance(name, str) and re.fullmatch(r"[\w$]+(?:\.[\w$]+)+", name) is not None
                and isinstance(method, str) and re.fullmatch(r"[\w$]+", method) is not None
                and isinstance(value.get("parameter_types"), str), "Malformed JUnit method identity")
        return name, method

    declared = {}
    for method in methods:
        key = identity(method)
        require(key not in declared, f"Duplicate JUnit method identity: {key}")
        declared[key] = method["parameter_types"]
    require(set(declared) == expected,
            f"JUnit method discovery mismatch: missing={sorted(expected - set(declared))}, unexpected={sorted(set(declared) - expected)}")
    ids = set()
    executed = Counter()
    display = Counter()
    legacy = Counter()
    for test in tests:
        key = identity(test)
        require(key in declared and test["parameter_types"] == declared[key], "JUnit test refers to an undeclared method")
        unique_id = test.get("id")
        require(isinstance(unique_id, str) and bool(unique_id) and unique_id not in ids, "Missing or duplicate JUnit execution ID")
        ids.add(unique_id)
        require(test.get("status") == "SUCCESSFUL", "JUnit test did not execute successfully")
        require(all(isinstance(test.get(field), str) and test[field].strip() for field in ("display_name", "legacy_name")),
                "Missing JUnit test display/legacy identity")
        executed[key] += 1
        display[(key[0], test["display_name"])] += 1
        legacy[(key[0], test["legacy_name"])] += 1
    require(set(executed) == expected,
            f"JUnit methods without successful test cases: {sorted(expected - set(executed))}")
    reported = Counter((case.attrib.get("classname", ""), case.attrib["name"]) for case in cases)
    require(reported == display or reported == legacy, "JUnit XML and execution identities disagree on the exact test cases")
    return {"path": path.relative_to(root).as_posix(), "sha256": sha256(path), "pid": pid, "methods": len(declared)}


def expected_server_ids(root: Path) -> set[str]:
    path = root / "src/gametest/java/com/kadamitas/fabricatedbackpacks/gametest/BackpackGameTests.java"
    source = java_declarations(path)
    names = re.findall(r"@GameTest\([^)]*\)\s+public\s+void\s+(\w+)\s*\(", source)
    require(bool(names) and len(set(names)) == len(names), "Missing or duplicate server-test declarations")
    require(len(names) == len(re.findall(r"@GameTest\b", source)), "Unrecognized server-test declaration; update the discovery audit")
    return {MOD_TEST_PREFIX + re.sub(r"([a-z0-9])([A-Z])", r"\1_\2", "BackpackGameTests_" + name).lower() for name in names}


def test_source_classes(root: Path) -> set[str]:
    result = set()
    for directory in ("src/test/java", "src/gametest/java"):
        for path in (root / directory).rglob("*.java"):
            source = java_declarations(path)
            package = re.search(r"\bpackage\s+([\w.]+)\s*;", source)
            if package is not None:
                result.add(package.group(1).replace(".", "/") + "/" + path.stem)
    return result



def unit_report(root: Path, started: float) -> dict:
    paths = sorted((root / "build/test-results/test").glob("TEST-*.xml"))
    require(paths, "No JUnit reports")
    cases = [case for path in paths for case in test_cases(path, started)]
    methods = expected_unit_methods(root)
    classes = {owner for owner, _ in methods}
    seen = {case.get("classname") for case in cases}
    require(classes == seen, f"JUnit discovery mismatch: missing={classes - seen}, unexpected={seen - classes}")
    execution = audit_unit_execution(root, methods, cases, started)
    return {"unit_tests": len(cases), "unit_test_classes": len(classes),
            "unit_test_methods": execution["methods"], "unit_execution": execution}


def server_report(root: Path, started: float, report_path: Path | None = None) -> dict:
    cases = test_cases(report_path or root / "build/gametest-results.xml", started)
    names = {case.attrib["name"] for case in cases}
    require(len(names) == len(cases), "Duplicate server-test results")
    actual = {name for name in names if name.startswith(MOD_TEST_PREFIX)}
    expected = expected_server_ids(root)
    require(actual == expected, f"Server discovery mismatch: missing={expected - actual}, unexpected={actual - expected}")
    require(names - actual <= {"minecraft:always_pass"}, "Unexpected non-mod server-test results")
    machine = sorted(name for name in actual if name.startswith(
        tuple(MOD_TEST_PREFIX + "backpack_game_tests_" + prefix for prefix in ("steam_", "conduit_"))))
    return {"server_tests": len(cases), "mod_server_tests": len(actual), "machine_tests": machine}
