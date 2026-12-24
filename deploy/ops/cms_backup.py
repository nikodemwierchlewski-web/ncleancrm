"""Private PostgreSQL dump plus the CMS uploads tree. Run during a write-free window.

cms_backup.py                                  makes a backup
cms_backup.py auto                             makes the nightly one and removes old nightly ones
cms_backup.py check COPY DATABASE DIRECTORY    restores a copy to a NEW database and a NEW directory and compares both
"""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tarfile
import tempfile
from datetime import datetime, timezone

import nightly

def backup(automatic=False):
    os.umask(0o077)
    expected = os.environ['CMS_BACKUP_DATABASE']
    uploads = Path(os.environ['CMS_UPLOADS']).resolve(strict=True)
    root = Path(os.environ['CMS_BACKUP_DIR']).resolve()
    if not expected or expected.startswith('nclean_crm') or not os.getenv('PGSERVICE'):
        raise ValueError('Specify a separate CMS database and libpq service')
    if not uploads.is_dir() or uploads.name != 'uploads' or root.is_relative_to(uploads):
        raise ValueError('Use a dedicated uploads directory and independent storage')
    actual, size = subprocess.check_output(['psql','-XAt','-F',' ','-v','ON_ERROR_STOP=1','-c',
        'SELECT current_database(),pg_database_size(current_database())'],text=True).split()
    if actual != expected:
        raise ValueError('Unexpected CMS database')
    root.mkdir(exist_ok=True,parents=True,mode=0o700)
    if automatic:
        nightly.make_room(root,int(size) + sum(p.stat().st_size for p in uploads.rglob('*') if p.is_file()))
    stamp = datetime.now(timezone.utc).strftime(('auto' if automatic else 'cms')+'-%Y%m%dT%H%M%S%fZ')
    with tempfile.TemporaryDirectory(dir=root,prefix='partial-') as tmp:
        folder = Path(tmp)
        dump = folder / 'cms.dump'
        with dump.open('xb') as stream:
            subprocess.run(['pg_dump','-Fc','--no-owner','--no-acl'],stdout=stream,check=True)
        subprocess.run(['pg_restore','--list',str(dump)],stdout=subprocess.DEVNULL,check=True)
        archive = folder / 'uploads.tar'
        def safe(item):
            if not (item.isfile() or item.isdir()):
                raise ValueError('Unexpected link or device in uploads')
            return item
        with tarfile.open(archive,'x',dereference=False) as out:
            out.add(uploads,arcname='uploads',filter=safe)
        with tarfile.open(archive,'r') as saved:
            count = sum(item.isfile() for item in saved)
        info = {'database':expected, 'files':count, 'sha256':{}}
        for path in (dump,archive):
            with path.open('rb') as data:
                info['sha256'][path.name] = hashlib.file_digest(data,'sha256').hexdigest()
        (folder/'manifest.json').write_text(json.dumps(info,indent=2))
        folder.rename(root/stamp)
    print(root/stamp)
    if automatic:
        nightly.finish(root,'cms')

def check(copy, database, directory):
    """Never touches the running site: the database and the directory must not exist yet."""
    os.umask(0o077)
    copy = Path(copy).resolve(strict=True)
    target = Path(directory).resolve()
    if not re.fullmatch(r'nclean_restore_[a-z0-9_]{1,40}',database) or target.exists():
        raise ValueError('Use a new nclean_restore_* database and a directory that does not exist')
    info = json.loads((copy/'manifest.json').read_text())
    for name in ('cms.dump','uploads.tar'):
        with (copy/name).open('rb') as data:
            if hashlib.file_digest(data,'sha256').hexdigest() != info['sha256'][name]:
                raise ValueError('Checksum mismatch: '+name)
    subprocess.run(['createdb','--maintenance-db='+info['database'],database],check=True)
    subprocess.run(['pg_restore','--exit-on-error','--single-transaction','--no-owner','--no-acl',
                    '--dbname='+database,str(copy/'cms.dump')],check=True)
    target.mkdir(parents=True,mode=0o700)
    with tarfile.open(copy/'uploads.tar') as saved:
        saved.extractall(target,filter='data')
    # The new directory stays private, the photos in it do not. After a move to their place the nightly backup must read them.
    for item in (target/'uploads', *(target/'uploads').rglob('*')):
        item.chmod(0o755 if item.is_dir() else 0o644)
    present = {str(p.relative_to(target/'uploads')) for p in (target/'uploads').rglob('*') if p.is_file()}
    if len(present) != info['files']:
        raise ValueError('Restored file count differs')
    used = subprocess.check_output(['psql','-XAt','-v','ON_ERROR_STOP=1','--dbname='+database,'-c',USED],text=True)
    names = {name for name in used.splitlines() if name}
    print(json.dumps({'database':database,'files':len(present),'used_images':len(names),
                      'missing_images':sorted(names-present)},ensure_ascii=False,indent=1))

# Every /uploads/ address stored in the content, so a missing photo is found before the switch.
USED = r"""
    SELECT DISTINCT split_part(split_part(m[1],'?',1),'#',1) FROM (
        SELECT to_jsonb(p)::text AS body FROM nclean_additional_pages p UNION ALL SELECT to_jsonb(p)::text FROM post p
        UNION ALL SELECT to_jsonb(o)::text FROM offer o UNION ALL SELECT to_jsonb(i)::text FROM offer_img_rel i
    ) c, regexp_matches(c.body,'/uploads/([^"''<>\\\\) ]+)','g') m
"""

if __name__ == '__main__':
    if len(sys.argv) == 1:
        backup()
    elif sys.argv[1:] == ['auto']:
        backup(automatic=True)
    elif len(sys.argv) == 5 and sys.argv[1] == 'check':
        check(*sys.argv[2:])
    else:
        sys.exit(__doc__)
