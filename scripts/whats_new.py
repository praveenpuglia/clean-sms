#!/usr/bin/env python3
"""Turns the upcoming What's new notes into a release's notes. Run by the Release workflow.

    scripts/whats_new.py stamp 4.1.0 --play-dir whatsnew --markdown release-notes.md

The bullets PRs add to `whats_new_next` in strings.xml become `whats_new_4_1_0` (shown in the app's What's new,
open by default on that version), a fresh empty `whats_new_next` goes on top, and the same bullets are written
as the Play Store's "What's new" (whatsnew-en-US, at most 500 characters) and the GitHub release's notes.
Fails without changing anything if there are no upcoming notes or they're too long for Play.
"""
import argparse
import html
import pathlib
import re
import sys

STRINGS = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res/values/strings.xml"
NEXT = re.compile(r'( *)<string-array name="whats_new_next">\n(.*?)\1</string-array>\n', re.S)
ITEM = re.compile(r"<item>(.*?)</item>", re.S)
PLAY_LIMIT = 500


def plain(item: str) -> str:
    """An Android string resource as the text the user sees."""
    return html.unescape(re.sub(r"\\(['\"])", r"\1", item)).replace("\\n", "\n")


def stamp(xml: str, version: str) -> tuple[str, list[str]]:
    match = NEXT.search(xml)
    if not match:
        sys.exit("strings.xml has no whats_new_next array")
    indent, body = match.group(1), match.group(2)
    items = ITEM.findall(body)
    points = items[1:]  # the first item is the heading shown on development builds
    if not points:
        sys.exit(f"::error::No What's new notes for v{version}: add them to whats_new_next in {STRINGS.name}")
    key = "whats_new_" + version.replace(".", "_")
    if f'name="{key}"' in xml:
        sys.exit(f"::error::{key} already exists in {STRINGS.name}")
    released = f'{indent}<string-array name="{key}">\n{indent}    <item>{version}</item>\n' + "".join(
        f"{indent}    <item>{p}</item>\n" for p in points
    ) + f"{indent}</string-array>\n"
    empty_next = f'{indent}<string-array name="whats_new_next">\n{indent}    <item>{items[0]}</item>\n{indent}</string-array>\n'
    xml = xml[: match.start()] + empty_next + released + xml[match.end():]
    ref = "<item>@array/whats_new_next</item>\n"
    at = xml.index(ref)
    line_start = xml.rindex("\n", 0, at) + 1
    xml = xml[: at + len(ref)] + xml[line_start:at] + f"<item>@array/{key}</item>\n" + xml[at + len(ref):]
    return xml, [plain(p) for p in points]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=["stamp"])
    parser.add_argument("version")
    parser.add_argument("--play-dir", type=pathlib.Path)
    parser.add_argument("--markdown", type=pathlib.Path)
    args = parser.parse_args()
    if not re.fullmatch(r"\d+\.\d+\.\d+", args.version):
        sys.exit(f"Not a version: {args.version}")

    xml, points = stamp(STRINGS.read_text(), args.version)
    play = "\n".join(f"• {p}" for p in points)
    if len(play) > PLAY_LIMIT:
        sys.exit(f"::error::What's new for v{args.version} is {len(play)} characters; Play allows {PLAY_LIMIT}. Shorten whats_new_next.")

    STRINGS.write_text(xml)
    if args.play_dir:
        args.play_dir.mkdir(parents=True, exist_ok=True)
        (args.play_dir / "whatsnew-en-US").write_text(play + "\n")
    if args.markdown:
        args.markdown.write_text("### What's new\n\n" + "".join(f"- {p}\n" for p in points))
    print(play)


if __name__ == "__main__":
    main()
