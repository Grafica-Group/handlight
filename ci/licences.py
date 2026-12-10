#!/usr/bin/env python3
"""ci/licences.py DEPENDENCIES_TXT LICENCES_TSV: every Maven group in a Gradle `dependencies` report must
match a line of the About screen's licence list (Commission 2403). A line's group matches exactly, or as a
prefix when it ends in a dot. Exit 0 when every group is covered, 1 when one is not (and names it), 2 when
the report holds no coordinates at all, so an empty or failed report cannot pass."""
import re
import sys

report, tsv = sys.argv[1], sys.argv[2]
groups = set()
for line in open(report):
    m = re.search(r'[+\\]--- ([A-Za-z0-9_.\-]+):([A-Za-z0-9_.\-]+)', line)
    if m:
        groups.add(m.group(1))
if not groups:
    print('no dependency coordinates in the report; nothing was checked')
    sys.exit(2)

entries = []
for line in open(tsv):
    if line.startswith('#') or not line.strip():
        continue
    entries.append(line.split('\t')[0].strip())


def covered(group):
    return any(group == e or (e.endswith('.') and group.startswith(e)) for e in entries)


missing = sorted(g for g in groups if not covered(g))
print(f'{len(groups)} groups in the runtime classpath: {", ".join(sorted(groups))}')
if missing:
    print(f'not in the licence list: {", ".join(missing)}')
    sys.exit(1)
print('every group is in the licence list')
