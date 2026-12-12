#!/usr/bin/env python3
"""ci/checked.py UI_XML TEXT: print "true" or "false", the checked state of the switch row that carries TEXT in a
uiautomator dump (Commission 2440). Compose puts the text on a child TextView and checkable/checked on the row
around it (measured on the API 34 emulator, run 49030564685), so this reads the node itself when it is checkable,
else its nearest checkable ancestor. Exit 1 when no node carries that text or none around it is checkable."""
import sys
import xml.etree.ElementTree as ET

path, text = sys.argv[1], sys.argv[2]
root = ET.parse(path).getroot()
parent = {c: p for p in root.iter() for c in p}
for node in root.iter('node'):
    if node.get('text') == text:
        n = node
        while n is not None and n.tag == 'node':
            if n.get('checkable') == 'true':
                print(n.get('checked'))
                sys.exit(0)
            n = parent.get(n)
        print(f'the node with text {text!r} has no checkable node around it', file=sys.stderr)
        sys.exit(1)
print(f'no node with text {text!r}', file=sys.stderr)
sys.exit(1)
