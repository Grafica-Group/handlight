#!/usr/bin/env python3
"""ci/tap.py UI_XML TEXT: print the centre "x y" of the node whose text is TEXT in a uiautomator dump.
Exit 1 when no node carries that text, so the emulator script stops rather than tapping nowhere."""
import re, sys, xml.etree.ElementTree as ET

path, text = sys.argv[1], sys.argv[2]
for node in ET.parse(path).iter('node'):
    if node.get('text') == text:
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.get('bounds')))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        sys.exit(0)
print(f'no node with text {text!r}', file=sys.stderr)
sys.exit(1)
