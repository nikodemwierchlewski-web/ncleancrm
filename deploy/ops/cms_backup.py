"""Private PostgreSQL dump plus the CMS uploads tree. Run during a write-free window."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tarfile
import tempfile
from datetime import datetime, timezone

def backup():
    os.umask(0o077)
    expected = os.environ['CMS_BACKUP_DATABASE']
    uploads = Path(os.environ['CMS_UPLOADS']).resolve(strict=True)
    root = Path(os.environ['CMS_BACKUP_DIR']).resolve()
    if not expected or expected.startswith('nclean_crm') or not os.getenv('PGSERVICE'):
        raise ValueError('Specify a separate CMS database and libpq service')
    if not uploads.is_dir() or uploads.name != 'uploads' or root.is_relative_to(uploads):
        raise ValueError('Use a dedicated uploads directory and independent storage')
    actual = subprocess.check_output(['psql','-XAt','-v','ON_ERROR_STOP=1','-c','SELECT current_database()'],text=True).strip()
    if actual != expected:
        raise ValueError('Unexpected CMS database')
    root.mkdir(exist_ok=True,parents=True,mode=0o700)
    stamp = datetime.now(timezone.utc).strftime('cms-%Y%m%dT%H%M%S%fZ')
    with tempfile.TemporaryDirectory(dir=root) as tmp:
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

if __name__ == '__main__':
    backup()
