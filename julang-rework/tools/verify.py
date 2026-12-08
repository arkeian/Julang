#!/usr/bin/env python3
"""Real local build/lint/test/scanner runner. A passed runner is NOT release readiness."""
import argparse, json, os, pathlib, shutil, subprocess, sys, time
from pathlib import Path

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--backend',action='store_true',help='Require backend build and tests')
    p.add_argument('--device',action='store_true',help='Require one connected device and instrumentation tests')
    p.add_argument('--secrets',action='store_true',help='Require local Gitleaks secret check')
    p.add_argument('--security',action='store_true',help='Require installed Gitleaks and OSV scanner; may retrieve public vulnerability data')
    p.add_argument('--install-reviewed-backend',action='store_true',help='Run npm ci if needed only after coordinator reviewed exact lockfile and lifecycle scripts')
    p.add_argument('--strict',action='store_true',help='Require backend, device, security and unsigned release build; does not replace manual gates')
    a=p.parse_args(); root=Path.cwd(); results=[]
    def record(name,status,detail):
        results.append({'name':name,'status':status,'detail':str(detail)}); print(f'[{status}] {name}: {detail}',flush=True)
    def run(name,cmd,cwd=root):
        print('\nRUN',name, ' '.join(map(str,cmd)),flush=True)
        try: r=subprocess.run([str(x) for x in cmd],cwd=cwd); record(name,'PASS' if r.returncode==0 else 'FAIL',f'exit {r.returncode}')
        except OSError as e: record(name,'BLOCKED',e)
    if not (root/'app').is_dir(): record('Android project','BLOCKED','run from actual repo root')
    elif os.name=='nt' and (root/'gradlew.bat').is_file():
        gradle=['cmd','/c',str(root/'gradlew.bat')]
    elif (root/'gradlew').is_file(): gradle=['bash',str(root/'gradlew')]
    else: record('Gradle wrapper','BLOCKED','missing gradlew'); gradle=None
    if (root/'app').is_dir() and gradle:
        # Keep sequential to avoid multiple processes writing the same Gradle build directory.
        run('Android debug build',gradle+[':app:assembleDebug','--console=plain'])
        run('Android lint',gradle+[':app:lintDebug','--console=plain'])
        run('Android unit tests',gradle+[':app:testDebugUnitTest','--console=plain'])
        if a.strict: run('Android release bundle (configured local signing only; no production key supplied by script)',gradle+[':app:bundleRelease','--console=plain'])
    if a.backend or a.strict:
        b=root/'backend'; pkg=b/'package.json'; npm=shutil.which('npm.cmd' if os.name=='nt' else 'npm')
        if not pkg.exists() or not npm: record('Backend','BLOCKED','backend/package.json or npm missing')
        else:
            scripts=json.loads(pkg.read_text()).get('scripts',{})
            if not (b/'node_modules').is_dir() and a.install_reviewed_backend and (b/'package-lock.json').is_file(): run('Reviewed backend dependency install',[npm,'ci'],b)
            if not (b/'node_modules').is_dir(): record('Backend dependencies','BLOCKED','review lockfile and install dependencies before tests (npm ci)')
            else:
                for script in ('build','test'):
                    if script not in scripts: record('Backend '+script,'BLOCKED','missing actual script')
                    else: run('Backend '+script,[npm,'run',script],b)
    else: record('Backend','NOT RUN','not requested')
    if a.device or a.strict:
        adb=shutil.which('adb')
        if not adb: record('Device','BLOCKED','adb not found')
        else:
            r=subprocess.run([adb,'devices'],capture_output=True,text=True)
            devices=[l.split()[0] for l in r.stdout.splitlines()[1:] if len(l.split())>=2 and l.split()[1]=='device']
            if r.returncode or len(devices)!=1: record('Device','BLOCKED',f'exactly one authorized test device required, found {len(devices)}')
            elif (root/'app').is_dir() and gradle: run('Android instrumentation',gradle+[':app:connectedDebugAndroidTest','--console=plain'])
    else: record('Device','NOT RUN','not requested; manual/device evidence remains necessary')
    if a.security or a.strict or a.secrets:
        scanners=[('gitleaks',['dir','--redact','--no-banner','.'])]
        if a.security or a.strict: scanners.append(('osv-scanner',['scan','source','-r','.']))
        for name,args in scanners:
            exe=shutil.which(name)
            if not exe: record(name,'BLOCKED','not installed; use reviewed official release')
            else: run(name,[exe,*args])
        # MobSF, ZAP, SBOM and scanner-specific controls are explicit separate evidence gates.
    else: record('Security scanners','NOT RUN','not requested; independent audits still required')
    if a.strict:
        run('Requirement traceability',[sys.executable,root/'julang-rework/tools/traceability.py','report','--strict'])
    print('\nRESULTS '+json.dumps({'timestamp':time.strftime('%Y-%m-%dT%H:%M:%S%z'),'results':results},ensure_ascii=False),flush=True)
    bad=any(x['status'] in ('FAIL','BLOCKED') for x in results)
    print('LOCAL TOOL GATE:', 'FAILED/BLOCKED' if bad else 'PASS (only requested executed checks; not release approval)')
    return int(bad)
if __name__=='__main__':
    try: sys.exit(main())
    except (OSError,ValueError) as e: print('BLOCKED:',e,file=sys.stderr); sys.exit(1)
