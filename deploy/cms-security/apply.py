"""Apply to the verified CMS snapshot after nclean-cms.patch. Never import local credentials."""
import hashlib
import json
from pathlib import Path
import subprocess
import sys

base = Path(__file__).resolve().parent
if len(sys.argv) != 2:
    raise SystemExit('Usage: python3 apply.py PATH_TO_CMS')
root = Path(sys.argv[1]).resolve(strict=True)
files = json.loads((base / 'manifest.json').read_text())
copies = []
for name, expected in files.items():
    path = root / name
    if path.resolve() != path or path.is_symlink():
        raise SystemExit(f'Unexpected symlink: {name}')
    actual = hashlib.sha256(path.read_bytes()).hexdigest() if path.exists() else None
    if actual != expected:
        raise SystemExit(f'Different CMS version or local edits in {name}. No changes applied.')
    template = base / (path.name.lstrip('.') + '.template')
    if template.is_file():
        copies.append((path, template.read_bytes()))

patch = str(base / 'changes.patch')
subprocess.run(['git', 'apply', '--check', patch], cwd=root, check=True)
subprocess.run(['git', 'apply', patch], cwd=root, check=True)
for path, content in copies:
    path.write_bytes(content)
print('CMS security changes applied. Configure external credentials before startup.')
