#!/usr/bin/env python3
"""Uploads one Modrinth version per jar.

usage: modrinth_upload.py <version> <prerelease true|false> <notes.md> <jar>...

Jars are named kumoe-<version>+<mc>.jar; <mc> becomes the Modrinth game version and the version number is
<version>+<mc>, the same string the in-game update checker compares. Needs MODRINTH_TOKEN and MODRINTH_PROJECT_ID.
A version number that already exists on Modrinth is skipped, so the workflow can be re-run.
"""
import json
import os
import re
import sys
import urllib.error
import urllib.request
import uuid

API = "https://api.modrinth.com/v2"
FABRIC_API = "P7dR8mSH"  # Fabric API's Modrinth project id
USER_AGENT = "kumoe-release-workflow"


def request(method, url, body=None, content_type=None):
    req = urllib.request.Request(url, data=body, method=method)
    req.add_header("Authorization", os.environ["MODRINTH_TOKEN"])
    req.add_header("User-Agent", USER_AGENT)
    if content_type:
        req.add_header("Content-Type", content_type)
    with urllib.request.urlopen(req) as res:
        return json.loads(res.read() or b"null")


def existing_versions(project):
    return {v["version_number"] for v in request("GET", f"{API}/project/{project}/version")}


def multipart(fields, files):
    boundary = uuid.uuid4().hex
    parts = []
    for name, value in fields.items():
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n'
                     f"Content-Type: application/json\r\n\r\n{value}\r\n".encode())
    for name, path in files.items():
        with open(path, "rb") as f:
            data = f.read()
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"; filename="{os.path.basename(path)}"\r\n'
                     "Content-Type: application/java-archive\r\n\r\n".encode() + data + b"\r\n")
    parts.append(f"--{boundary}--\r\n".encode())
    return b"".join(parts), f"multipart/form-data; boundary={boundary}"


def main():
    version, prerelease, notes_file, jars = sys.argv[1], sys.argv[2] == "true", sys.argv[3], sys.argv[4:]
    project = os.environ["MODRINTH_PROJECT_ID"]
    notes = open(notes_file, encoding="utf-8").read()
    have = existing_versions(project)
    for jar in jars:
        m = re.search(r"\+([0-9][0-9.]*)\.jar$", jar)
        if not m:
            sys.exit(f"Cannot read the Minecraft version from {jar}")
        mc = m.group(1)
        number = f"{version}+{mc}"
        if number in have:
            print(f"{number} is already on Modrinth, skipping")
            continue
        data = {
            "name": f"Kumoe {version} for {mc}",
            "version_number": number,
            "changelog": notes,
            "dependencies": [{"project_id": FABRIC_API, "dependency_type": "required"}],
            "game_versions": [mc],
            "version_type": "beta" if prerelease else "release",
            "loaders": ["fabric"],
            "featured": not prerelease,
            "project_id": project,
            "file_parts": ["jar"],
            "primary_file": "jar",
        }
        body, ctype = multipart({"data": json.dumps(data)}, {"jar": jar})
        try:
            request("POST", f"{API}/version", body, ctype)
        except urllib.error.HTTPError as e:
            sys.exit(f"Modrinth rejected {number}: {e.code} {e.read().decode(errors='replace')}")
        print(f"Published {number}")


if __name__ == "__main__":
    main()
