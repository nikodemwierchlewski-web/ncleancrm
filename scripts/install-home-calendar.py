"""Insert the first-party CRM loader into a copy of the CMS homepage. No writes in place."""
from pathlib import Path
import argparse
import re

tag = b'<script defer src="/crm/js/nclean-calendar.js?v=3"></script>'
parser = argparse.ArgumentParser()
parser.add_argument("source", type=Path)
parser.add_argument("output", type=Path)
args = parser.parse_args()
html = args.source.read_bytes()
if b'nclean-calendar.js' in html:
    parser.error("Calendar already installed")
ends = list(re.finditer(rb'</body\s*>', html, re.I))
if len(ends) != 1 or not re.search(rb'''id\s*=\s*["']Home["']''', html):
    parser.error("Expected NClean homepage with #Home and one closing body tag")
offset = ends[0].start()
with args.output.open('xb') as output:
    output.write(html[:offset]+tag+b'\n'+html[offset:])
