#!/usr/bin/env python3
"""W06 reproducible local proof. Does not seal, commit, merge, run devices or self-approve."""
import argparse,datetime,fnmatch,json,pathlib,subprocess,sys,tempfile,xml.etree.ElementTree as ET,hashlib
ROOT=pathlib.Path(__file__).resolve().parents[2]
OUT=ROOT/'docs/julang/packages/W06/evidence'
parser=argparse.ArgumentParser();parser.add_argument('--http',action='store_true');parser.add_argument('--benchmark',action='store_true');args=parser.parse_args()
OUT.mkdir(parents=True,exist_ok=True);results=[]
def run(name,command,log):
 started=datetime.datetime.now(datetime.timezone.utc).isoformat()
 with (OUT/log).open('w') as stream:
  p=subprocess.run(command,cwd=ROOT,stdout=stream,stderr=subprocess.STDOUT)
 body=(OUT/log).read_text()
 status='PASS' if p.returncode==0 else 'BLOCKED' if 'listen EPERM' in body or 'Read-only file system' in body else 'FAIL'
 results.append(dict(name=name,command=command,exitCode=p.returncode,status=status,startedUtc=started,evidence=str((OUT/log).relative_to(ROOT))))
 print(name,status,'exit',p.returncode,flush=True)
 return p.returncode
build=run('TypeScript build',['node','backend/node_modules/typescript/bin/tsc','-p','backend/tsconfig.json'],'typescript.txt')
if build==0:
 for file in ['domain','concurrency','migration','retrieval','canonical-places']:
  run('Backend '+file,['node',f'backend/dist/test/community/{file}.test.js'],file+'-final.txt')
 run('Migration CLI dry-run',['node','backend/migrations/community/fixture-migration.cjs','dry-run'],'migration-dry-run-final.json')
 if args.http:run('Real HTTP integration',['node','backend/dist/test/community/http.test.js'],'http-final.txt')
 else:results.append(dict(name='Real HTTP integration',status='NOT RUN',reason='Use --http in a localhost-authorized parent context'))
 if args.benchmark:run('Bounded synthetic query probe',['node','feature-tools/community/benchmark.cjs'],'benchmark-final.json')
run('JVM rules, repository and place journey',['bash','feature-tools/community/test-java.sh'],'java-final.txt')
run('Native and instrumentation Java source/type probe',['python','feature-tools/community/compile-native.py'],'native-compile-final.txt')
with tempfile.TemporaryDirectory(prefix='w06-res-',dir='/tmp') as temp:
 run('Owned Android strings compile',['/home/fedora/Android/Sdk/build-tools/36.0.0/aapt2','compile','app/src/main/res/values/rw_community_strings.xml','-o',str(pathlib.Path(temp)/'strings.zip')],'aapt2-final.txt')
run('Gradle wrapper environment probe',['bash','gradlew','--offline','--version'],'gradle-probe-final.txt')
# Read-only package gate checks. Never mutate coordinator state.
base=subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip()
paths=set(subprocess.check_output(['git','diff','--name-only','--no-renames','d9a08c577b6264882e4de116ea950ea4adda3629','--'],cwd=ROOT,text=True).splitlines())
paths.update(subprocess.check_output(['git','ls-files','--others','--exclude-standard'],cwd=ROOT,text=True).splitlines())
pkg=next(p for p in json.loads((ROOT/'julang-rework/contracts/packages.json').read_text())['packages'] if p['id']=='W06')
bad=sorted(p for p in paths if not any(fnmatch.fnmatch(p,pattern) for pattern in pkg['owned']))
results.append(dict(name='Owned path and base check',status='PASS' if not bad and base=='d9a08c577b6264882e4de116ea950ea4adda3629' else 'FAIL',base=base,outsidePaths=bad,ownedChangeCount=len(paths)))
ET.parse(ROOT/'app/src/main/res/values/rw_community_strings.xml')
results.extend([dict(name='Gradle APK, lint and Gradle unit gate',status='BLOCKED',reason='Read-only worker Gradle distribution lock; parent must run serialized build/lint/unit commands'),dict(name='Device, SQLite instrumentation and actual screenshots',status='BLOCKED',reason='Parent owns approved device setup; no device execution or screenshot in worker'),dict(name='Independent package review and coordinator integration',status='BLOCKED',reason='Coordinator sealing/review required; worker cannot self-approve')])
report=dict(timestampUtc=datetime.datetime.now(datetime.timezone.utc).isoformat(),environment={'node':subprocess.check_output(['node','--version'],text=True).strip(),'python':sys.version.split()[0],'platform':sys.platform},results=results,sourceAuditSha256=hashlib.sha256((ROOT/'docs/julang/packages/W06/SOURCE_AUDIT.md').read_bytes()).hexdigest(),packageGate='BLOCKED' if any(r['status'] in ['FAIL','BLOCKED','NOT RUN'] for r in results) else 'PASS')
(OUT/'results.json').write_text(json.dumps(report,indent=2)+'\n')
print('W06 package gate:',report['packageGate'],'(local results are not release approval)')
raise SystemExit(1 if report['packageGate']!='PASS' else 0)
