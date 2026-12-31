#!/usr/bin/env python3
"""Stops the build when a text file holds an emoji or something that looks like a secret."""
import pathlib, re, subprocess, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
BINARY = {".ttf", ".png", ".ico", ".jar", ".jks", ".apk", ".wav"}
EMOJI = re.compile("[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B00-\u2BFF\uFE0F\u20E3\U000E0020-\U000E007F]")
SECRET = re.compile(r"sb_secret_[A-Za-z0-9]|-----BEGIN [A-Z ]*PRIVATE KEY|eyJ[A-Za-z0-9_-]{20,}\.eyJ|(PASSWORD|SUPABASE_KEY)=[^\s$<\"]{6,}")

names = subprocess.run(["git", "ls-files", "-co", "--exclude-standard"], cwd=ROOT, capture_output=True, text=True, check=True).stdout.split("\n")
problems = []
for name in filter(None, names):
    path = ROOT / name
    if path.suffix in BINARY or not path.is_file(): continue
    for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if EMOJI.search(line): problems.append(f"{name}:{number}: emoji")
        if name != "tools/check_text.py" and SECRET.search(line): problems.append(f"{name}:{number}: looks like a secret")
print("\n".join(problems) or "Texts are fine")
sys.exit(1 if problems else 0)
