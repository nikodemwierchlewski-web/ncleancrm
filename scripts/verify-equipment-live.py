"""Live equipment checks on a NEW disposable PostgreSQL container only.
Requires built JAR, Docker, Python Playwright + bcrypt and Java 17.
Example: python scripts/verify-equipment-live.py --work-dir /tmp/nclean-equipment-qa --java /path/to/java
The runner never uses compose, .local, existing volumes or application credentials.
"""
import argparse
import shutil
import os,sys,uuid,subprocess,time,socket,urllib.request
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('--work-dir',type=Path,required=True)
parser.add_argument('--java',default='java')
parser.add_argument('--chromium',default='/usr/bin/chromium')
parser.add_argument('--webkit',nargs='?',const='launch',metavar='ws://…',help='Silnik Safari, jak na iPhonie, zamiast Chromium: z playwright install webkit albo z serwera Playwright pod podanym adresem.')
parser.add_argument('--equipment-only',action='store_true',help='Sprzęt i serwis; to samo co bez wyboru zestawu.')
parser.add_argument('--lean-workflow-only',action='store_true')
parser.add_argument('--audit-fixes-only',action='store_true')
parser.add_argument('--depreciation-only',action='store_true')
parser.add_argument('--job-defaults-only',action='store_true')
parser.add_argument('--customer-sources-only',action='store_true')
parser.add_argument('--customer-insights-only',action='store_true')
parser.add_argument('--daily-only',action='store_true',help='Cel, Dzisiaj, przypomnienia, notatki, koszty, szkice i logowanie.')
parser.add_argument('--settlement-only',action='store_true',help='Rozliczenie wizyty, zamknięcie dnia i tankowanie do pełna.')
parser.add_argument('--screens-only',action='store_true',help='Wszystkie ekrany na danych jak po trzech miesiącach pracy.')
parser.add_argument('--online-only',action='store_true',help='Rezerwacja klienta na telefonie i odpowiedź właściciela.')
parser.add_argument('--context-path',default='/crm',choices=['','/crm'])
args=parser.parse_args()
sys.path.insert(0,str(Path(__file__).resolve().parent))
import bcrypt
from playwright.sync_api import Error,sync_playwright
from browser_equipment_checks import verify_equipment
from browser_audit_fix_checks import verify_audit_fixes
from browser_lean_workflow_checks import verify_lean_workflow
from browser_photo_checks import verify_photo_controls
from browser_day_shortcuts_checks import verify_day_shortcuts
from browser_depreciation_checks import verify_depreciation
from browser_job_defaults_checks import verify_job_defaults
from browser_customer_sources_checks import verify_customer_sources
from browser_customer_insights_checks import verify_customer_insights
from browser_goal_checks import verify_main_goal
from browser_today_checks import verify_today_workspace
from browser_entity_reminder_checks import verify_entity_reminders
from browser_lean_checks import verify_lean_disclosures
from browser_reliability_checks import verify_daily_reliability
from browser_settlement_checks import verify_automatic_settlement
from browser_closeout_checks import verify_historical_closeout
from browser_full_tank_checks import verify_full_tank
from browser_screen_checks import verify_screens
from browser_login_checks import verify_login
from browser_online_checks import verify_online
root=Path(__file__).resolve().parents[1];out=args.work_dir.resolve()
if not shutil.which(args.java):parser.error('Wskaż Java 17 przez --java.')
if not (root/'target/nclean-crm-0.0.1-SNAPSHOT.jar').is_file():parser.error('Najpierw zbuduj JAR przez ./mvnw verify.')
out.mkdir(parents=True,exist_ok=True)
# Zestawy zapisują wizyty na „dzisiaj”. Gdy w trakcie minie północ, „dzisiaj” w CRM jest już innym dniem.
now=datetime.now(ZoneInfo('Europe/Warsaw'))
if now.hour==23 and now.minute>=50:time.sleep((60-now.minute)*60-now.second+5)
owner='equipment-qa';password=uuid.uuid4().hex;pgpass=uuid.uuid4().hex
name='nclean-equipment-qa-'+uuid.uuid4().hex[:10]
def free_port():
 with socket.socket() as probe:
  probe.bind(('127.0.0.1',0));return str(probe.getsockname()[1])
port=free_port()
envfile=out/'postgres.env';envfile.write_text('POSTGRES_PASSWORD='+pgpass+'\nPOSTGRES_USER=qa\nPOSTGRES_DB=qa\nPGPORT='+port+'\n');envfile.chmod(0o600)
# Sieć hosta, nasłuch tylko lokalny. Kontener z własną siecią zmienia przy starcie i usunięciu interfejsy komputera,
# a Chromium w sąsiednim zestawie zrywa wtedy pobierane pliki strony (net::ERR_NETWORK_CHANGED).
subprocess.run(['docker','run','-d','--name',name,'--env-file',str(envfile),'--network','host','--tmpfs','/var/lib/postgresql/data','postgres@sha256:00bac32e99d4924150fa2a55aa5ae7ef0cea493b04f9484af55219ca20152a57','-c','listen_addresses=127.0.0.1'],check=True,stdout=subprocess.DEVNULL)
for _ in range(60):
 if subprocess.run(['docker','exec',name,'pg_isready','-h','127.0.0.1','-U','qa','-d','qa'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL).returncode==0:break
 time.sleep(.5)
# Te same konta, które ma serwer: program nie może zmieniać tabel, robi to osobne konto migracji.
for database,script in (('qa','crm-konta.sql'),('nclean_crm','crm-uprawnienia.sql')):
 subprocess.run(['docker','exec','-i',name,'psql','-q','-X','-v','ON_ERROR_STOP=1','-U','qa','-d',database],input=(root/'deploy/ops'/script).read_text(encoding='utf-8'),text=True,check=True,stdout=subprocess.DEVNULL)
def sql(text):subprocess.run(['docker','exec','-i',name,'psql','-q','-U','qa','-d','nclean_crm'],input=text,text=True,check=True,stdout=subprocess.DEVNULL)
sql(''.join(f"ALTER ROLE nclean_crm_{role} PASSWORD '{pgpass}';" for role in ('migrator','runtime')))
appport=free_port()
env={k:v for k,v in os.environ.items() if not k.startswith(('CRM_','SPRING_','SERVER_'))}
database='jdbc:postgresql://127.0.0.1:'+port+'/nclean_crm'
env.update(CRM_DB_URL=database,CRM_DB_USERNAME='nclean_crm_runtime',CRM_DB_PASSWORD=pgpass,SPRING_FLYWAY_URL=database,SPRING_FLYWAY_USER='nclean_crm_migrator',SPRING_FLYWAY_PASSWORD=pgpass,CRM_ADMIN_USERNAME=owner,CRM_ADMIN_PASSWORD_HASH=bcrypt.hashpw(password.encode(),bcrypt.gensalt()).decode())
copies=out/'backups';copies.mkdir(exist_ok=True)
for end in ('','.sha256'):(copies/('nclean-20260102-120000-aB3dE6.dump'+end)).write_text('synthetic-qa-only')
log=(out/'app.log').open('w')
process=subprocess.Popen([args.java,'-jar',str(root/'target/nclean-crm-0.0.1-SNAPSHOT.jar'),'--spring.config.location=classpath:/application.yml','--spring.profiles.active=integration,tycoon','--server.port='+str(appport),'--server.servlet.context-path='+args.context_path,'--crm.backup.directory='+str(copies),'--crm.online.public='+str(args.online_only).lower()],env=env,cwd=root,stdout=log,stderr=subprocess.STDOUT)
base=f'http://127.0.0.1:{appport}'+args.context_path
try:
 for _ in range(120):
  try:
   if urllib.request.urlopen(base+'/login',timeout=1).status==200:break
  except Exception:time.sleep(.5)
  if process.poll() is not None:raise RuntimeError('Application startup failed; see private QA app.log')
 with sync_playwright() as p:
  browser=p.webkit.launch() if args.webkit=='launch' else p.webkit.connect(args.webkit) if args.webkit else p.chromium.launch(executable_path=args.chromium,args=['--no-sandbox'])
  # Safari: przez service worker test nie widzi zapytań, a po angielsku ginął tam przecinek w kwotach.
  context=browser.new_context(**({'service_workers':'block','locale':'en-US'} if args.webkit else {}));page=context.new_page();errors=[]
  # Safari zgłasza jako błąd każde zapytanie przerwane przejściem na inny ekran.
  page.on('pageerror',lambda e:None if args.webkit and 'due to access control checks' in e.message else errors.append(f"{e.message} na {page.url} {(e.stack or '').splitlines()[1:3]}"))
  # Błąd skryptu bywa skutkiem niewczytanego pliku. Bez tej listy nie widać, czego zabrakło i dlaczego.
  missed=[];page.on('requestfailed',lambda r:missed.append(f'{r.failure} {r.url}') if r.resource_type in ('script','stylesheet') else None);page.on('response',lambda r:missed.append(f'{r.status} {r.url}') if r.status>=400 and r.request.resource_type in ('script','stylesheet') else None)
  if args.webkit:
   # Proces sieciowy tego silnika na Linuksie czasem pada. Nowy nie zna ciasteczek, więc wygląda to jak wylogowanie.
   # Oddajemy je tylko wtedy, gdy zgubiła je sama przeglądarka. Po wylogowaniu przez CRM jest tam nowe ciasteczko strony logowania.
   kept=[]
   def goto(address,enter=page.goto,**options):
    known=context.cookies()
    if known:kept[:]=known
    elif kept:print('Przeglądarka testowa zgubiła ciasteczka, przywracam je');context.add_cookies(kept)
    try:return enter(address,**options)
    except Error as problem:  # na Linuksie ten silnik czasem sam nie otworzy adresu; drugie wejście działa
     if 'WebKit encountered an internal error' not in problem.message:raise
     return enter(address,**options)
   page.goto=goto
  page.goto(base+'/login');page.locator('[name=username]').fill(owner);page.locator('[name=password]').fill(password);page.locator('button[type=submit]').click();page.wait_for_url('**/today')
  if args.lean_workflow_only:
   verify_lean_workflow(page,base,out);verify_photo_controls(page,base);verify_day_shortcuts(page,base,out)
  elif args.audit_fixes_only:verify_audit_fixes(page,base,out)
  elif args.customer_insights_only:verify_customer_insights(page,base,out)
  elif args.customer_sources_only:verify_customer_sources(page,base,out)
  elif args.job_defaults_only:verify_job_defaults(page,base,out,sql)
  elif args.depreciation_only:verify_depreciation(page,base,out)
  elif args.daily_only:
   # Kolejność ma znaczenie: przypomnienia i podsumowania korzystają z wizyt z pierwszego kroku.
   for check in (verify_main_goal,verify_today_workspace,verify_entity_reminders,verify_lean_disclosures,verify_daily_reliability):check(page,base,out)
   verify_login(browser,base,owner,password,out)
  elif args.settlement_only:
   for check in (verify_automatic_settlement,verify_historical_closeout,verify_full_tank):check(page,base,out)
  elif args.screens_only:verify_screens(page,base,out,sql)
  elif args.online_only:verify_online(browser,page,base,out)
  else:verify_equipment(page,base,out)
  assert not errors,(errors,missed)
  # Nocna kopia robi się na koncie, które może tylko czytać. Bez prawa do choć jednej tabeli nie powstałaby wcale.
  subprocess.run(['docker','exec',name,'pg_dump','-U','nclean_crm_backup','-d','nclean_crm','-Fc'],check=True,stdout=subprocess.DEVNULL)
  print('PASS no JS errors; context path '+(args.context_path or '/')+'; Java 17; synthetic isolated PostgreSQL',flush=True);browser.close()
finally:
 process.terminate();process.wait(timeout=30);log.close();subprocess.run(['docker','stop',name],stdout=subprocess.DEVNULL,check=False)
 subprocess.run(['docker','rm',name],stdout=subprocess.DEVNULL,check=False)  # Only our own new tmpfs QA container; no volumes.
