#!/usr/bin/env python3
"""Fails when a Java file has more comment lines than 10 % of its code lines.

    python3 config/comments/comment-ratio.py src            # every Java file under src
    python3 config/comments/comment-ratio.py Foo.java ...   # the given files
"""
import os
import sys

MAX_PERCENT = 10
VIOLATION = 2


def count(path):
    code = comments = 0
    in_block = False
    with open(path, encoding="utf-8") as source:
        for raw in source:
            line = raw.strip()
            if not line:
                continue
            if in_block:
                comments += 1
                in_block = "*/" not in line
            elif line.startswith("//"):
                comments += 1
            elif line.startswith("/*"):
                comments += 1
                in_block = "*/" not in line
            else:
                code += 1
    return code, comments


def java_files(targets):
    for target in targets:
        if os.path.isdir(target):
            for folder, _, names in os.walk(target):
                yield from (os.path.join(folder, name) for name in sorted(names) if name.endswith(".java"))
        elif target.endswith(".java") and os.path.isfile(target):
            yield target


def main():
    if len(sys.argv) < 2:
        print(__doc__, file=sys.stderr)
        return 1
    failures = []
    for path in java_files(sys.argv[1:]):
        code, comments = count(path)
        allowed = code * MAX_PERCENT // 100
        if comments > allowed:
            failures.append(f"{path}: {comments} comment lines for {code} code lines (maximum allowed: {allowed}).")
    if failures:
        print("\n".join(failures), file=sys.stderr)
        print(
            f"Comment lines must not exceed {MAX_PERCENT} % of the code lines of a file. "
            "Delete the comments that restate the code and keep only a non-obvious why. "
            "Do not add code to raise the limit.",
            file=sys.stderr,
        )
        return VIOLATION
    return 0


if __name__ == "__main__":
    sys.exit(main())
