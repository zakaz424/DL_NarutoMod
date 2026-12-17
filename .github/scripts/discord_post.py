#!/usr/bin/env python3
"""Posts one version's changelog (and the mod jar) to a Discord channel via webhook.

Usage: discord_post.py <version> [jar]
Env:
  DISCORD_WEBHOOK  webhook URL; empty -> dry run (prints what would be sent)
  DISCORD_LANGS    which changelog languages to post, in order (default "en,ru")
  DISCORD_MENTION  optional text before the post, e.g. "@everyone" or "<@&ROLE_ID>"
  DISCORD_LINK     optional download page link added under the title
Only the Python standard library is used.
"""
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
import uuid

CHANGELOG = "CHANGELOG.md"
MOD_NAME = "Chakra & Jutsu"
COLOR = 0x3B82F6
EMBED_LIMIT = 4000  # Discord allows 4096 characters in an embed description
LANG_TITLES = {"ru": "Список изменений", "en": "Changelog"}


def section_for(version: str) -> str:
    text = open(CHANGELOG, encoding="utf-8").read()
    m = re.search(r"^## +" + re.escape(version) + r"\b.*?$(.*?)(?=^## |\Z)", text, re.M | re.S)
    if not m:
        sys.exit(f"No '## {version}' section in {CHANGELOG}")
    return m.group(1).strip()


def split_langs(section: str) -> dict:
    """Splits a section into {'en': ..., 'ru': ...} by **EN** / **RU** markers."""
    parts = re.split(r"^\*\*(EN|RU)\*\*\s*$", section, flags=re.M)
    langs = {}
    for i in range(1, len(parts) - 1, 2):
        langs[parts[i].lower()] = parts[i + 1].strip()
    if not langs:
        langs["ru"] = section
    return langs


def chunks(text: str, limit: int = EMBED_LIMIT) -> list:
    """Cuts text into pieces under the limit, only between lines."""
    out, cur = [], ""
    for line in text.splitlines():
        while len(line) > limit:  # a single giant line: hard cut
            out.append(line[:limit])
            line = line[limit:]
        if len(cur) + len(line) + 1 > limit:
            out.append(cur.rstrip())
            cur = ""
        cur += line + "\n"
    if cur.strip():
        out.append(cur.rstrip())
    return out


def send(url: str, payload: dict, file_path: str | None = None) -> None:
    body_json = json.dumps(payload, ensure_ascii=False).encode("utf-8")
    if file_path:
        boundary = uuid.uuid4().hex
        name = os.path.basename(file_path)
        with open(file_path, "rb") as f:
            data = f.read()
        body = b"".join([
            f"--{boundary}\r\nContent-Disposition: form-data; name=\"payload_json\"\r\n"
            "Content-Type: application/json\r\n\r\n".encode(), body_json, b"\r\n",
            f"--{boundary}\r\nContent-Disposition: form-data; name=\"files[0]\"; filename=\"{name}\"\r\n"
            "Content-Type: application/java-archive\r\n\r\n".encode(), data, b"\r\n",
            f"--{boundary}--\r\n".encode(),
        ])
        ctype = f"multipart/form-data; boundary={boundary}"
    else:
        body, ctype = body_json, "application/json"

    for attempt in range(5):
        req = urllib.request.Request(url + ("&" if "?" in url else "?") + "wait=true", data=body,
                                     headers={"Content-Type": ctype, "User-Agent": "chakrajutsu-release"})
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                r.read()
            time.sleep(1)  # stay well under the webhook rate limit
            return
        except urllib.error.HTTPError as e:
            if e.code == 429:
                retry = json.loads(e.read() or b"{}").get("retry_after", 2)
                time.sleep(float(retry) + 0.5)
                continue
            sys.exit(f"Discord answered {e.code}: {e.read().decode(errors='replace')}")
    sys.exit("Discord kept rate-limiting, gave up")


def main() -> None:
    version = sys.argv[1]
    jar = sys.argv[2] if len(sys.argv) > 2 and sys.argv[2] else None
    url = os.environ.get("DISCORD_WEBHOOK", "").strip()
    wanted = [l.strip().lower() for l in (os.environ.get("DISCORD_LANGS") or "en,ru").split(",") if l.strip()]
    mention = os.environ.get("DISCORD_MENTION", "").strip()
    link = os.environ.get("DISCORD_LINK", "").strip()

    langs = split_langs(section_for(version))
    order = [l for l in wanted if l in langs] or list(langs)

    messages = []
    for lang in order:
        for i, piece in enumerate(chunks(langs[lang])):
            embed = {"description": piece, "color": COLOR}
            if i == 0:
                embed["title"] = f"{MOD_NAME} {version} — {LANG_TITLES.get(lang, lang.upper())}"
            messages.append({"embeds": [embed]})

    # The jar goes first, as its own message; then the changelogs.
    if jar:
        messages.insert(0, {"content": f"**{MOD_NAME} {version}**" + (f"\n{link}" if link else "")})
    first = messages[0]
    if link and "embeds" in first:
        first["embeds"][0]["url"] = link
    if mention:
        first["content"] = (mention + "\n" + first.get("content", "")).strip()
        first["allowed_mentions"] = {"parse": ["everyone", "roles", "users"]}
    else:
        first["allowed_mentions"] = {"parse": []}
    for m in messages:
        m["username"] = MOD_NAME
        m.setdefault("allowed_mentions", {"parse": []})

    if not url:
        print(f"DRY RUN (no DISCORD_WEBHOOK): {len(messages)} message(s), jar={jar}")
        for m in messages:
            if "embeds" not in m:
                print(f"--- file: {m['content']}")
                continue
            e = m["embeds"][0]
            print(f"--- {e.get('title', '(continued)')} [{len(e['description'])} chars]")
            print(e["description"][:300] + ("…" if len(e["description"]) > 300 else ""))
        return

    for i, m in enumerate(messages):
        send(url, m, jar if (jar and i == 0) else None)
    print(f"Posted {version} to Discord: {len(messages)} message(s)")


if __name__ == "__main__":
    main()
