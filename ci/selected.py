#!/usr/bin/env python3
"""ci/selected.py UI_XML: print the text of every checked or selected node in a uiautomator dump, one per
line, the sensitivity row that is chosen among them (Commission 2383).

Compose merges a selectable Row's text into one accessibility node, or leaves the text on a child; so a
node counts as chosen when it, or an ancestor, is checked="true" or selected="true", and its text is
printed. Exit 0 always; the caller compares the lines with what it expects."""
import sys
import xml.etree.ElementTree as ET

root = ET.parse(sys.argv[1]).getroot()
parent = {child: node for node in root.iter() for child in node}


def chosen(node):
    while node is not None:
        if node.get('checked') == 'true' or node.get('selected') == 'true':
            return True
        node = parent.get(node)
    return False


for node in root.iter('node'):
    if node.get('text') and chosen(node):
        print(node.get('text'))
