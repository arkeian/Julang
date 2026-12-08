#!/usr/bin/env python3
"""Reproduce owned W05 checks. No installs, permission changes, network listeners or gate bypass."""
from pathlib import Path
import argparse,subprocess,tempfile,json,hashlib,datetime,os,fnmatch
p=argparse.ArgumentParser(description=__doc__);p.add_argument('--baseline-build',type=Path);a=p.parse_args()
root=Path(__file__).resolve().parents[2];logs=Path(tempfile.mkdtemp(prefix='julang-w05-evidence-'))
out=root/'docs/julang/packages/W05/EVIDENCE_INDEX.json'
records=[]
def run(name,cmd,cwd=root):
    started=datetime.datetime.now().astimezone().isoformat();r=subprocess.run(list(map(str,cmd)),cwd=cwd,capture_output=True,text=True)
    log=logs/(name+'.log');log.write_text(r.stdout+r.stderr)
    records.append({'name':name,'command':[str(x) for x in cmd],'cwd':'.' if cwd==root else str(cwd.relative_to(root)),'timestamp':started,'exitCode':r.returncode,'status':'PASS' if r.returncode==0 else 'FAIL','rawLog':str(log),'logSha256':hashlib.sha256(log.read_bytes()).hexdigest(),'sanitizedOutput':(r.stdout+r.stderr).replace(str(root),'$WORKTREE').replace(str(Path.home()),'$USER_HOME')[-12000:]})
    print(name,records[-1]['status'],'exit',r.returncode,flush=True)
run('jvm',['python','feature-tools/places/test_jvm.py'])
run('backend-build',['npm','run','build'],root/'backend')
if records[-1]['exitCode']==0:
    run('backend-domain',['node','dist/test/places/directory.test.js'],root/'backend')
    run('backend-api',['node','dist/test/places/api.test.js'],root/'backend')
run('resources',['python','feature-tools/discover/check_resources.py','--java-output',str(logs/'r')])
if a.baseline_build and records[-1]['exitCode']==0:
    run('android-signatures',['python','feature-tools/places/compile_android.py','--baseline-build',str(a.baseline_build),'--owned-r-java',str(logs/'r/R.java')])
run('svg',['python','julang-rework/tools/svg_check.py','assets/discover/illustrations'])
run('secrets',['python','feature-tools/places/scan_owned.py'])
run('diff-check',['git','diff','--check'])
packages=json.loads((root/'julang-rework/contracts/packages.json').read_text())['packages'];owned=next(x['owned'] for x in packages if x['id']=='W05')
changed=set(subprocess.check_output(['git','diff','--name-only','d9a08c577b6264882e4de116ea950ea4adda3629'],cwd=root,text=True).splitlines())
changed.update(subprocess.check_output(['git','ls-files','--others','--exclude-standard'],cwd=root,text=True).splitlines())
bad=[x for x in changed if not any(fnmatch.fnmatchcase(x,pat) for pat in owned)]
records.append({'name':'ownership','status':'FAIL' if bad else 'PASS','exitCode':int(bool(bad)),'outsideOwnedPaths':bad,'checkedChangedFileCount':len(changed)})
versions={}
for name,cmd in [('java',['java','-version']),('node',['node','--version']),('npm',['npm','--version']),('python',['python','--version']),('gitleaks',['gitleaks','version'])]:
    r=subprocess.run(cmd,capture_output=True,text=True);versions[name]=(r.stdout+r.stderr).strip().splitlines()[0]
summary={'timestamp':datetime.datetime.now().astimezone().isoformat(),'base':'d9a08c577b6264882e4de116ea950ea4adda3629','contractVersion':'v1','versions':versions,'checks':records,'limitations':['Owned-resource link and javac signatures are not a complete APK/lint/Gradle result.','API tests dispatch real Express/W03/Node HTTP objects in-process; no network listening.','No device, screenshots, TalkBack, real ML Kit inference or Android reconnect/process-death journey was executed.','Final coordinator Gradle/full HTTP/secret-gate/device review remains required.']}
out.write_text(json.dumps(summary,indent=2,ensure_ascii=False)+'\n')
raise SystemExit(int(any(r['exitCode'] for r in records)))
