"""Nightly copies on the server, shared by crm_ops.py and cms_backup.py. A disk full of copies would stop the live databases too."""
from datetime import date
import os
from pathlib import Path
import re
import shutil
import time

# Nothing else is ever removed, so copies made by hand or before an update stay.
AUTOMATIC = re.compile(r'auto-(\d{4})(\d\d)(\d\d)T\d{12}Z(\.dump)?')
INTERRUPTED = re.compile(r'auto-.*\.partial|partial-.*')
RESERVE = 1 << 30


def automatic(folder):
    """Newest first."""
    return sorted((p for p in folder.iterdir() if AUTOMATIC.fullmatch(p.name)), key=lambda p: p.name, reverse=True)


def delete(item):
    if item.is_dir():
        shutil.rmtree(item)
    else:
        item.unlink()


def remove(copy):
    # The copy itself goes last, so the next night finishes an interrupted removal.
    copy.with_suffix('.json').unlink(missing_ok=True)
    delete(copy)


def make_room(folder, needed):
    """Before a new copy. When the disk is too small, the oldest nightly copies go first, but two always stay."""
    for left in list(folder.iterdir()):
        if INTERRUPTED.fullmatch(left.name) and left.stat().st_mtime < time.time() - 12 * 3600:
            delete(left)
    while shutil.disk_usage(folder).free < needed + RESERVE:
        old = automatic(folder)[2:]
        if not old:
            raise ValueError('Nightly copy skipped: not enough free disk space.')
        remove(old[-1])


def finish(folder, name):
    """After a new copy. The seven newest stay, and the last one from each of the four newest weeks."""
    if os.getenv('STATE_DIRECTORY'):
        # Only the time of the last good copy, which the CRM shows to the owner (crm.backup.server).
        mark = Path(os.environ['STATE_DIRECTORY']) / name
        mark.touch()
        mark.chmod(0o644)
    weeks = []
    for index, copy in enumerate(automatic(folder)):
        week = date(*map(int, AUTOMATIC.fullmatch(copy.name).groups()[:3])).isocalendar()[:2]
        last = week not in weeks
        if last:
            weeks.append(week)
        if index >= 7 and not (last and len(weeks) <= 4):
            remove(copy)
