#!/usr/bin/env python3
"""ci/checked.py UI_XML TEXT: print "true" or "false", the checked state of the node whose text is TEXT in a
uiautomator dump (a switch row, Commission 2440). Exit 1 when no node carries that text."""
import sys
import xml.etree.ElementTree as ET

path, text = sys.argv[1], sys.argv[2]
for node in ET.parse(path).iter('node'):
    if node.get('text') == text:
        print(node.get('checked'))
        sys.exit(0)
print(f'no node with text {text!r}', file=sys.stderr)
sys.exit(1)
