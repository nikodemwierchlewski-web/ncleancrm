"""Exercise the real PowerShell updater with a fake Docker CLI, never a real installation."""
import argparse,json,os,pathlib,shutil,subprocess,uuid
parser=argparse.ArgumentParser();parser.add_argument('--pwsh',default='pwsh');parser.add_argument('--work-dir',type=pathlib.Path,required=True);args=parser.parse_args()
root=pathlib.Path(__file__).resolve().parents[1];work=args.work_dir.resolve()/('pc-update-'+uuid.uuid4().hex);work.mkdir(parents=True)
cli=work/'bin';cli.mkdir();docker=cli/'docker'
docker.write_text('''#!/usr/bin/env python3
import sys,os,json,pathlib
args=sys.argv[1:];scenario=os.environ['QA_SCENARIO']
with open(os.environ['QA_LOG'],'a') as out:out.write(json.dumps(args)+'\\n')
if args[:1]==['inspect']:
 print(json.dumps([{'Destination':'/run/secrets/config','Type':'bind','Name':''},{'Destination':'/var/lib/postgresql/data','Type':'volume','Name':'other-data' if scenario=='wrong-mount' else 'ncleancrm-pc-data'}]));sys.exit(0)
if args==['volume','ls','-q']:
 print('other-data');print('ncleancrm-pc-data' if scenario in ['init-existing','reconnect','reconnect-again','reconnect-fail'] else 'ncleancrm-pc-data-copy');sys.exit(0)
if args[:1]==['compose']:
 cmd=args[3:]
 if cmd[-1:]==['init']:
  for name in ['application-local.properties','postgres-password','postgres-admin-password']:pathlib.Path('.local',name).write_text('synthetic-qa-only')
 if cmd[-1:]==['rollback'] and scenario=='rollback-fail':sys.exit(26)
 if cmd[-1:]==['password'] and scenario=='password-fail':sys.exit(27)
 if cmd[-1:]==['nclean-new-passwords.sh'] and scenario=='reconnect-fail':sys.exit(28)
 if cmd==['ps','-a','-q','postgres']:print('qa-database');sys.exit(0)
 if cmd==['ps','-q','app','backup']:
  if scenario!='stopped-backup-fail':print('qa-old-app')
  if scenario not in ['stopped-backup-fail','first-backup-fail']:print('qa-old-copies')
  sys.exit(0)
 if cmd[:1]==['build'] and scenario=='build-fail':sys.exit(23)
 if cmd[-1:] == ['backup'] and scenario in ['backup-fail','first-backup-fail','stopped-backup-fail']:sys.exit(24)
 if cmd[:1]==['up'] and scenario=='up-fail':sys.exit(25)
print('QA docker')
''');docker.chmod(0o700)
results=[]
for scenario in ['success','wrong-mount','build-fail','backup-fail','first-backup-fail','stopped-backup-fail','up-fail']:
    home=work/scenario;(home/'scripts').mkdir(parents=True);(home/'.local').mkdir()
    shutil.copy(root/'scripts/CRM-PC.ps1',home/'scripts/CRM-PC.ps1')
    for name in ['application-local.properties','postgres-password','postgres-admin-password']:(home/'.local'/name).write_text('synthetic-qa-only')
    log=home/'calls.jsonl';env={**os.environ,'PATH':str(cli)+os.pathsep+os.environ['PATH'],'QA_SCENARIO':scenario,'QA_LOG':str(log),'POWERSHELL_TELEMETRY_OPTOUT':'1'}
    run=subprocess.run([args.pwsh,'-NoLogo','-NoProfile','-File',str(home/'scripts/CRM-PC.ps1'),'-Action','Update'],env=env,capture_output=True,text=True)
    calls=[json.loads(x) for x in log.read_text().splitlines()];commands=[x[3:] for x in calls if x[0]=='compose']
    stopped=['stop','app','backup'] in commands;resumed=[x[1:] for x in calls if x[0]=='start'];up=any(x[:1]==['up'] for x in commands);built=['build','app','postgres'] in commands
    assert (run.returncode==0)==(scenario=='success'),(scenario,run.stderr)
    # The version before automatic copies has only the app container.
    assert resumed=={'backup-fail':[['qa-old-app','qa-old-copies']],'first-backup-fail':[['qa-old-app']]}.get(scenario,[]),(scenario,calls)
    assert stopped==(scenario in ['success','backup-fail','first-backup-fail','stopped-backup-fail','up-fail']),(scenario,calls)
    assert up==(scenario in ['success','up-fail']),(scenario,calls)
    assert built==(scenario!='wrong-mount'),(scenario,calls)
    if stopped:assert commands.index(['build','app','postgres'])<commands.index(['stop','app','backup'])
    results.append({'scenario':scenario,'pass':True,'oldContainerResumed':bool(resumed),'migrationStartAttempted':up})
for scenario,action in [('rollback',['Rollback','-BackupFile','nclean-qa.dump']),('rollback-fail',['Rollback','-BackupFile','nclean-qa.dump']),
                        ('rollback-path',['Rollback','-BackupFile','../nclean-qa.dump']),('rollback-no-file',['Rollback']),
                        ('wrong-mount',['Rollback','-BackupFile','nclean-qa.dump']),('init-fresh',['Init']),('init-existing',['Init'])]:
    home=work/('action-'+scenario);(home/'scripts').mkdir(parents=True);shutil.copy(root/'scripts/CRM-PC.ps1',home/'scripts/CRM-PC.ps1')
    if action[0]!='Init':
        (home/'.local').mkdir()
        for name in ['application-local.properties','postgres-password','postgres-admin-password']:(home/'.local'/name).write_text('synthetic-qa-only')
    log=home/'calls.jsonl';env={**os.environ,'PATH':str(cli)+os.pathsep+os.environ['PATH'],'QA_SCENARIO':scenario,'QA_LOG':str(log),'POWERSHELL_TELEMETRY_OPTOUT':'1'}
    run=subprocess.run([args.pwsh,'-NoLogo','-NoProfile','-File',str(home/'scripts/CRM-PC.ps1'),'-Action',*action],env=env,capture_output=True,text=True)
    calls=[json.loads(x) for x in log.read_text().splitlines()];commands=[x[3:] for x in calls if x[0]=='compose']
    assert (run.returncode==0)==(scenario in ['rollback','init-fresh']),(scenario,run.stdout,run.stderr)
    assert (['stop','app','backup'] in commands)==(scenario in ['rollback','rollback-fail']),(scenario,calls)
    assert any(x[-1:]==['rollback'] for x in commands)==(scenario in ['rollback','rollback-fail']),(scenario,calls)
    # The old code must be selected before anything starts again; data is never dropped.
    assert not any(x[:1]==['up'] for x in commands) and not any({'down','rm','prune'} & set(x) for x in calls),(scenario,calls)
    assert any(x[-1:]==['init'] for x in commands)==(scenario=='init-fresh') and (['volume','create','ncleancrm-pc-data'] in calls)==(scenario=='init-fresh'),(scenario,calls)
    results.append({'scenario':scenario,'action':action[0],'pass':True})
# A forgotten password and a lost program folder must have a way out which never touches the data.
FRESH=['up','-d','--no-build','--force-recreate','--wait','--wait-timeout','180'];APP=FRESH+['app','backup'];DATABASE=FRESH+['postgres']
for scenario,action,secrets in [('password','Password',True),('password-fail','Password',True),('password-no-files','Password',False),
                                ('reconnect','Reconnect',False),('reconnect-again','Reconnect',True),('reconnect-fail','Reconnect',False),('reconnect-no-volume','Reconnect',False)]:
    home=work/('action-'+scenario);(home/'scripts').mkdir(parents=True);shutil.copy(root/'scripts/CRM-PC.ps1',home/'scripts/CRM-PC.ps1')
    if secrets:
        (home/'.local').mkdir()
        for name in ['application-local.properties','postgres-password','postgres-admin-password']:(home/'.local'/name).write_text('synthetic-qa-only')
    log=home/'calls.jsonl';env={**os.environ,'PATH':str(cli)+os.pathsep+os.environ['PATH'],'QA_SCENARIO':scenario,'QA_LOG':str(log),'POWERSHELL_TELEMETRY_OPTOUT':'1'}
    run=subprocess.run([args.pwsh,'-NoLogo','-NoProfile','-File',str(home/'scripts/CRM-PC.ps1'),'-Action',action],env=env,capture_output=True,text=True)
    calls=[json.loads(x) for x in log.read_text().splitlines()];commands=[x[3:] for x in calls if x[0]=='compose' and x[1:]!=['version']]
    assert (run.returncode==0)==(scenario in ['password','reconnect','reconnect-again']),(scenario,run.stdout,run.stderr)
    assert not any({'down','rm','prune','create'} & set(x) for x in calls),(scenario,calls)
    done=[x[-1] if x[0] in ['--profile','exec'] else x for x in commands]
    expected={'password':['password',APP],'password-fail':['password'],'password-no-files':[],'reconnect-no-volume':[],
              'reconnect':[['build','app','postgres'],'init',['stop','app','backup'],DATABASE,'nclean-new-passwords.sh','backup',APP],
              'reconnect-again':[['build','app','postgres'],['stop','app','backup'],DATABASE,'nclean-new-passwords.sh','backup',APP],
              'reconnect-fail':[['build','app','postgres'],'init',['stop','app','backup'],DATABASE,'nclean-new-passwords.sh']}[scenario]
    assert done==expected,(scenario,done)
    results.append({'scenario':scenario,'action':action,'pass':True})
home=work/'action-status';(home/'scripts').mkdir(parents=True);shutil.copy(root/'scripts/CRM-PC.ps1',home/'scripts/CRM-PC.ps1');(home/'.local').mkdir()
for name in ['application-local.properties','postgres-password','postgres-admin-password']:(home/'.local'/name).write_text('synthetic-qa-only')
env={**os.environ,'PATH':str(cli)+os.pathsep+os.environ['PATH'],'QA_SCENARIO':'status','QA_LOG':str(home/'calls.jsonl'),'POWERSHELL_TELEMETRY_OPTOUT':'1'}
status=lambda:subprocess.run([args.pwsh,'-NoLogo','-NoProfile','-File',str(home/'scripts/CRM-PC.ps1'),'-Action','Status'],env=env,capture_output=True,text=True,check=True).stdout
assert 'No backup yet' in status()
for age,name in enumerate(['auto-newest.dump','nclean-older.dump']):
    copy=home/'.local/pc-backups'/name;copy.write_text('synthetic-qa-only');os.utime(copy,(1e9-age*1e5,)*2)
assert 'Latest backup: auto-newest.dump' in status()
results.append({'scenario':'status','action':'Status','pass':True})
print(json.dumps(results,indent=2))
