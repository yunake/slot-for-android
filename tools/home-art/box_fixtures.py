#!/usr/bin/env python3
"""Fetch the real boxes BoxArtFixturesTest cuts (android/app/src/test/.../BoxArtFixturesTest.kt).

The boxes are the publishers' artwork, so none is kept in the repository: `box-fixtures.tsv`
lists them by their libretro-thumbnails name, with the cut slot. makes of each, and this script
fetches them into android/app/build/box-fixtures. Without them the test is skipped.

    python3 tools/home-art/box_fixtures.py
    (cd android && ./gradlew :app:testDebugUnitTest --tests '*BoxArtFixturesTest*')
"""
import hashlib
import pathlib
import sys
import urllib.parse
import urllib.request

HERE = pathlib.Path(__file__).resolve().parent
MANIFEST = HERE / 'box-fixtures.tsv'
OUT = HERE.parent.parent / 'android' / 'app' / 'build' / 'box-fixtures'
RAW = 'https://raw.githubusercontent.com/libretro-thumbnails/{repo}/master/Named_Boxarts/{name}.png'


def fixtures(path=MANIFEST):
    """The manifest's rows as dicts; `#` lines are comments."""
    rows = []
    for line in path.read_text().splitlines():
        if not line.strip() or line.startswith('#'):
            continue
        platform, region, shell, repo, name, expect = line.split('\t')
        rows.append({'platform': platform, 'region': region, 'shell': shell, 'repo': repo,
                     'name': name, 'expect': expect})
    return rows


def file_name(row):
    return f"{row['platform']}-{hashlib.sha1(row['name'].encode()).hexdigest()[:12]}.png"


def get(repo, name):
    url = RAW.format(repo=repo, name=urllib.parse.quote(name))
    req = urllib.request.Request(url, headers={'User-Agent': 'slot-box-fixtures'})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def fetch(row):
    body = get(row['repo'], row['name'])
    # A box shared with another dump is a git symlink: its text is the other file's name.
    if not body.startswith(b'\x89PNG') and len(body) < 300 and body.endswith(b'.png'):
        body = get(row['repo'], body.decode()[:-4])
    if not body.startswith(b'\x89PNG'):
        raise ValueError('not a PNG')
    return body


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    failed = 0
    for row in fixtures():
        dest = OUT / file_name(row)
        if dest.exists():
            continue
        try:
            dest.write_bytes(fetch(row))
            print('ok  ', row['platform'], row['name'])
        except Exception as e:  # noqa: BLE001 - report and go on
            failed += 1
            print('fail', row['platform'], row['name'], e, file=sys.stderr)
    return 1 if failed else 0


if __name__ == '__main__':
    sys.exit(main())
