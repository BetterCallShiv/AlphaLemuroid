#!/usr/bin/env python3
"""Validates the Android string resources of every module and language.

Usage: python3 scripts/check_translations.py [--summary] [--list-identical]

The default resources (res/values) are the reference. The script exits with status 1
when it finds an error. Values that are intentionally the same as in English are listed
in scripts/check_translations_allowlist.txt. Strings that must never be translated are
marked with translatable="false" in the default resources.
"""
import argparse
import re
import sys
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ALLOWLIST = Path(__file__).with_name("check_translations_allowlist.txt")

# Locales that inherit everything from the default resources on purpose.
FALLBACK_LOCALES = {"en-rUS"}

# Plural categories that whole numbers can select (Unicode CLDR).
PLURALS = {
    "ar": {"zero", "one", "two", "few", "many", "other"},
    "ca": {"one", "many", "other"}, "es": {"one", "many", "other"},
    "fr": {"one", "many", "other"}, "it": {"one", "many", "other"},
    "pt": {"one", "many", "other"},
    "cs": {"one", "few", "other"}, "ro": {"one", "few", "other"}, "sr": {"one", "few", "other"},
    "pl": {"one", "few", "many", "other"}, "ru": {"one", "few", "many", "other"},
    "uk": {"one", "few", "many", "other"},
    "iw": {"one", "two", "other"},
    "ja": {"other"}, "ko": {"other"}, "vi": {"other"}, "zh": {"other"},
}
DEFAULT_PLURALS = {"one", "other"}
# Categories that stand for exactly one number, so that the number can be written as a word or left out.
EXACT_PLURALS = {
    "ar": {"zero", "one", "two"}, "iw": {"one", "two"},
    "ca": {"one"}, "es": {"one"}, "it": {"one"}, "cs": {"one"}, "ro": {"one"}, "pl": {"one"},
}
DEFAULT_EXACT_PLURALS = {"one"}
INEXACT_ONE = {"fr", "pt", "ru", "uk", "sr"}
# Valid categories that whole numbers below one million never select, or that only older Android versions use.
OPTIONAL_PLURALS = {
    "ca": {"many"}, "es": {"many"}, "fr": {"many"}, "it": {"many"}, "pt": {"many"},
    "cs": {"many"}, "iw": {"many"},
}

PLACEHOLDER = re.compile(r"%(?:(\d+)\$)?([+0,]*\d*(?:\.\d+)?)([sdfxX%])")
ESCAPE = re.compile(r"\\(u[0-9a-fA-F]{4}|.|$)", re.S)
RESOURCE = re.compile(r"<(string|plurals|string-array)\s+name=\"([^\"]+)\"([^>]*?)(?:/>|>(.*?)</\1>)", re.S)
ITEM = re.compile(r"<item(?:\s+quantity=\"(\w+)\")?\s*>(.*?)</item>", re.S)
TAG = re.compile(r"(?:&lt;|<)\s*(/?)\s*(\w+)[^&>]*?(/?)\s*(?:&gt;|>)")
LINK = re.compile(r"https?://[\w./?=&#%-]*[\w/]", re.ASCII)


def read(path):
    """Returns {name: (kind, attributes, value)} with the raw XML text, and the duplicated names."""
    text = re.sub(r"<!--.*?-->", "", path.read_text(encoding="utf-8"), flags=re.S)
    found, duplicates = {}, []
    for kind, name, attributes, body in RESOURCE.findall(text):
        if name in found:
            duplicates.append(name)
        if kind == "string":
            value = body
        elif kind == "plurals":
            value = dict(ITEM.findall(body))
        else:
            value = [item for _, item in ITEM.findall(body)]
        found[name] = (kind, attributes, value)
    return found, duplicates


def placeholders(text):
    """Argument index, format and type of every placeholder, independent of the order in the text."""
    result, position = Counter(), 0
    for index, flags, kind in PLACEHOLDER.findall(text):
        if kind == "%":
            result["%%"] += 1
            continue
        if not index:
            position += 1
            index = "#%d" % position
        result["%s$%s%s" % (index, flags.strip(), kind)] += 1
    return result


def text_problems(text):
    problems = []
    for escape in ESCAPE.findall(text):
        if len(escape) != 5 and escape not in set("n't\"\\@?u#") - {"u"}:
            problems.append("invalid escape \\%s" % escape)
    plain = ESCAPE.sub("", text)
    if "'" in plain or "&apos;" in plain:
        problems.append("apostrophe without escape")
    if '"' in plain or "&quot;" in plain:
        problems.append("quotation mark without escape")
    if "\ufffd" in text:
        problems.append("broken character encoding")
    return problems


def compare(source, target, exact=False):
    problems = text_problems(target)
    if not target.strip():
        return problems + ["empty value"]
    if placeholders(source) != placeholders(target) and not (exact and not placeholders(target)):
        problems.append("placeholders differ: %s / %s" % (dict(placeholders(source)), dict(placeholders(target))))
    elif placeholders(source) and "%" in PLACEHOLDER.sub("", target):
        problems.append("single percent sign in a formatted string")
    if Counter(TAG.findall(source)) != Counter(TAG.findall(target)):
        problems.append("markup differs")
    if Counter(LINK.findall(source)) != Counter(LINK.findall(target)):
        problems.append("links differ")
    if source.count("\\n") != target.count("\\n"):
        problems.append("number of line breaks differs")
    if re.findall(r"\$[A-Z]{3,}", source) != re.findall(r"\$[A-Z]{3,}", target):
        problems.append("text marker differs")
    if "xliff:g" in source and source.count("xliff:g") != target.count("xliff:g"):
        problems.append("xliff markup differs")
    for edge in (r"^[ \u00a0]+(?!\s)", r"(?<!\s)[ \u00a0]+$"):
        a, b = re.search(edge, source), re.search(edge, target)
        if bool(a) != bool(b):
            problems.append("leading or trailing whitespace differs")
    return problems


def needs_language(text):
    """True when a value contains words, so that an English copy is suspicious."""
    text = ESCAPE.sub(" ", PLACEHOLDER.sub(" ", text))
    return bool(re.search(r"[A-Za-z]{2,}", text))


def load_allowlist():
    allowed = defaultdict(set)
    for line in ALLOWLIST.read_text(encoding="utf-8").splitlines() if ALLOWLIST.exists() else []:
        line = line.split("#", 1)[0].strip()
        if line:
            name, locales = line.split(":", 1)
            allowed[name.strip()] |= set(locales.split())
    return allowed


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--summary", action="store_true", help="print the coverage of every language")
    parser.add_argument("--list-identical", action="store_true", help="print all values identical to English")
    options = parser.parse_args()

    errors, identical = [], defaultdict(set)
    total, covered = 0, Counter()
    allowed = load_allowlist()
    modules = sorted(p.parent for p in ROOT.glob("*/src/main/res/values") if list(p.glob("strings*.xml")))
    locales = sorted({p.parent.name[len("values-"):] for m in modules for p in m.glob("values-*/strings*.xml")})

    for module in modules:
        label = module.relative_to(ROOT).parts[0]

        def load(folder):
            merged = {}
            for path in sorted((module / folder).glob("*.xml")):
                where = path.relative_to(ROOT)
                try:
                    ET.parse(path)
                except ET.ParseError as error:
                    errors.append("%s: invalid XML: %s" % (where, error))
                    continue
                values, duplicates = read(path)
                errors.extend("%s: duplicate entry %s" % (where, name) for name in duplicates)
                errors.extend("%s: %s is also defined in another file" % (where, n) for n in values if n in merged)
                merged.update(values)
            return merged

        source = load("values")
        for name, (kind, _, value) in source.items():
            for text in [value] if kind == "string" else value.values() if kind == "plurals" else value:
                errors.extend("%s values: %s: %s" % (label, name, p) for p in text_problems(text))
        reference = {n: v for n, v in source.items() if 'translatable="false"' not in v[1]}
        total += len(reference)

        for locale in locales:
            target = load("values-" + locale)
            where = "%s values-%s" % (label, locale)
            language = locale.split("-")[0]
            for name in target:
                if name not in source:
                    errors.append("%s: obsolete entry %s" % (where, name))
                elif name not in reference:
                    errors.append("%s: %s must not be translated" % (where, name))
            for name, (kind, _, value) in reference.items():
                if name not in target:
                    if locale not in FALLBACK_LOCALES:
                        errors.append("%s: missing %s" % (where, name))
                    continue
                other_kind, _, other = target[name]
                if other_kind != kind:
                    errors.append("%s: %s has the wrong resource type" % (where, name))
                    continue
                covered[locale] += 1
                exact = set()
                if kind == "string":
                    pairs = [(value, other, name)]
                elif kind == "plurals":
                    expected = PLURALS.get(language, DEFAULT_PLURALS)
                    optional = OPTIONAL_PLURALS.get(language, set())
                    if expected - optional - set(other):
                        errors.append("%s: %s lacks the quantities %s" % (where, name, sorted(expected - optional - set(other))))
                    if set(other) - expected - optional:
                        errors.append("%s: %s has unused quantities %s" % (where, name, sorted(set(other) - expected - optional)))
                    exact = set() if language in INEXACT_ONE else EXACT_PLURALS.get(language, DEFAULT_EXACT_PLURALS)
                    pairs = [(value["other"], text, "%s[%s]" % (name, q)) for q, text in other.items()]
                else:
                    if len(value) != len(other):
                        errors.append("%s: %s has %d items instead of %d" % (where, name, len(other), len(value)))
                    pairs = [(a, b, "%s[%d]" % (name, i)) for i, (a, b) in enumerate(zip(value, other))]
                for a, b, item in pairs:
                    errors.extend("%s: %s: %s" % (where, item, problem) for problem in compare(a, b, item.split("[")[-1].rstrip("]") in exact))
                    if a == b and needs_language(a) and locale not in FALLBACK_LOCALES:
                        identical[name].add(locale)
                        if not {"*", locale, language} & allowed[name]:
                            errors.append("%s: %s is the same as in English: %s" % (where, item, a[:60]))

    if options.list_identical:
        for name in sorted(identical):
            print("%s: %s" % (name, " ".join(sorted(identical[name]))))
    if options.summary:
        print("Translatable resources: %d" % total)
        for locale in locales:
            note = "  (falls back to the default resources)" if locale in FALLBACK_LOCALES else ""
            print("%-8s %5d  %6.2f%%%s" % (locale, covered[locale], 100.0 * covered[locale] / total, note))
    for error in errors:
        print(error)
    print("%d modules, %d languages, %d errors" % (len(modules), len(locales), len(errors)))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
