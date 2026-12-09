#!/usr/bin/env python3
"""Prints the release notes for a tag (e.g. v1.1.0) as Markdown.

Uses the "## 1.1.0" section of CHANGELOG.md when there is one; otherwise lists the commit subjects since the
previous tag, grouped by conventional commit type (feat, fix, ...). Merge commits are left out.
"""
import re
import subprocess
import sys

GROUPS = [("feat", "Features"), ("fix", "Fixes"), ("perf", "Performance"), ("refactor", "Changes"),
          ("docs", "Documentation"), ("test", "Tests"), ("build", "Build"), ("ci", "Build"), ("chore", "Other")]


def changelog_section(version):
    try:
        text = open("CHANGELOG.md", encoding="utf-8").read()
    except FileNotFoundError:
        return None
    m = re.search(r"^## \[?v?" + re.escape(version) + r"\]?[^\n]*\n(.*?)(?=^## |\Z)", text, re.M | re.S)
    return m.group(1).strip() if m and m.group(1).strip() else None


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True, check=False).stdout.strip()


def from_commits(tag):
    previous = git("describe", "--tags", "--abbrev=0", tag + "^")
    rng = f"{previous}..{tag}" if previous else tag
    subjects = git("log", "--no-merges", "--format=%s", rng).splitlines()
    grouped = {}
    for s in subjects:
        m = re.match(r"^(\w+)(?:\([^)]*\))?!?: (.+)$", s)
        kind, text = (m.group(1), s) if m else ("other", s)
        title = next((t for k, t in GROUPS if k == kind), "Other")
        grouped.setdefault(title, []).append(text)
    order = [t for _, t in GROUPS] + ["Other"]
    out = []
    for title in dict.fromkeys(order):
        if title in grouped:
            out.append(f"### {title}\n" + "\n".join(f"- {s}" for s in grouped[title]))
    since = f" since {previous}" if previous else ""
    return ("\n\n".join(out) or "No changes listed.") + f"\n\n_Commits{since}._"


def main():
    tag = sys.argv[1]
    version = tag[1:] if tag.startswith("v") else tag
    print(changelog_section(version) or from_commits(tag))


if __name__ == "__main__":
    main()
