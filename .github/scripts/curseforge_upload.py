#!/usr/bin/env python3
"""Uploads one built jar to CurseForge.

Usage: curseforge_upload.py <version> <jar> <changelog.md> <minecraft version>
Env:
  CURSEFORGE_TOKEN       API token (repository secret)
  CURSEFORGE_PROJECT_ID  numeric project id (repository variable)
  DRY_RUN                "false" uploads; anything else only checks and prints
API: https://support.curseforge.com/support/solutions/articles/9000197321
Only the Python standard library is used.
"""
import json
import os
import sys
import urllib.error
import urllib.request
import uuid

API = "https://minecraft.curseforge.com/api"
MOD_NAME = "Chakra & Jutsu"


def call(path: str, token: str, body: bytes | None = None, ctype: str | None = None):
    headers = {"X-Api-Token": token, "User-Agent": "chakrajutsu-release"}
    if ctype:
        headers["Content-Type"] = ctype
    try:
        with urllib.request.urlopen(urllib.request.Request(API + path, data=body, headers=headers), timeout=180) as r:
            return json.loads(r.read())
    except urllib.error.HTTPError as e:
        sys.exit(f"::error::CurseForge answered {e.code}: {e.read().decode(errors='replace')[:1500]}")


def main() -> None:
    version, jar, notes, minecraft = sys.argv[1:5]
    token = os.environ.get("CURSEFORGE_TOKEN", "").strip()
    project = os.environ.get("CURSEFORGE_PROJECT_ID", "").strip()
    dry = os.environ.get("DRY_RUN", "true").strip().lower() != "false"

    with open(notes, encoding="utf-8") as f:
        changelog = f.read().strip()
    with open(jar, "rb") as f:
        data = f.read()
    if not changelog:
        sys.exit(f"{notes} is empty")

    # The first line of the notes ("# ...") may carry a release name; its English half goes into the file title.
    title = changelog.splitlines()[0].lstrip("# ").split(" / ")[0].strip()
    prefix = f"{MOD_NAME} {version}"
    if not title.startswith(prefix) or len(title) > 80:
        title = prefix

    targets = [minecraft, "NeoForge", "Java 21", "Client", "Server"]
    metadata = {
        "changelog": changelog,
        "changelogType": "markdown",
        "displayName": title,
        "gameVersionNames": targets,
        "releaseType": "alpha" if "alpha" in version else "beta" if "beta" in version else "release",
    }
    print(f"{metadata['displayName']} [{metadata['releaseType']}] for {', '.join(targets)}; "
          f"{os.path.basename(jar)} {len(data)} bytes; changelog {len(changelog)} chars")

    missing = [n for n, v in (("secret CURSEFORGE_TOKEN", token), ("variable CURSEFORGE_PROJECT_ID", project)) if not v]
    if missing and not dry:
        sys.exit("Not set: " + ", ".join(missing))
    if missing:
        print("::warning::Not set yet: " + ", ".join(missing))
    if project and not project.isdigit():
        sys.exit("CURSEFORGE_PROJECT_ID must be a number")

    if token:  # read-only: proves the token works and the names exist
        known = {v["name"] for v in call("/game/versions", token)}
        unknown = [t for t in targets if t not in known]
        if unknown:
            sys.exit(f"CurseForge does not know: {', '.join(unknown)}")
        print(f"::notice::Token accepted, version names are known, project id {project or 'not set'}")
    if dry:
        print("DRY RUN: nothing uploaded")
        return

    boundary = uuid.uuid4().hex
    body = b"".join([
        f'--{boundary}\r\nContent-Disposition: form-data; name="metadata"\r\n'
        "Content-Type: application/json\r\n\r\n".encode(), json.dumps(metadata, ensure_ascii=False).encode("utf-8"), b"\r\n",
        f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{os.path.basename(jar)}"\r\n'
        "Content-Type: application/java-archive\r\n\r\n".encode(), data, b"\r\n",
        f"--{boundary}--\r\n".encode(),
    ])
    # No retries: a lost answer does not mean a lost upload, and a second try could publish twice.
    answer = call(f"/projects/{project}/upload-file", token, body, f"multipart/form-data; boundary={boundary}")
    print(f"::notice::Uploaded, CurseForge file id {answer.get('id')}")


if __name__ == "__main__":
    main()
