#!/usr/bin/env python3
"""Scan all W05 source/evidence paths, with no rules suppressed and no dependencies installed."""
import pathlib, shutil, subprocess, sys, tempfile
root=pathlib.Path(__file__).resolve().parents[2]
exe=shutil.which('gitleaks')
if not exe: raise SystemExit('BLOCKED: reviewed gitleaks executable not available')
patterns=['app/src/main/java/com/example/julang/rework/{f}',
          'app/src/test/java/com/example/julang/rework/{f}',
          'app/src/androidTest/java/com/example/julang/rework/{f}',
          'fixtures/{f}','feature-tools/{f}','assets/{f}','app/src/main/assets/rework/{f}']
paths=[root/p.format(f=f) for f in ['places','discover','reviews'] for p in patterns]
paths += [root/'backend/src/places',root/'backend/test/places',root/'docs/julang/packages/W05']
paths += [root/'app/src/main/res']  # Includes every owned resource filename, with no exclusions.
failed=False
for p in paths:
    if not p.exists(): continue
    result=subprocess.run([exe,'dir','--redact','--no-banner',str(p)],capture_output=True,text=True)
    print(('PASS' if result.returncode==0 else 'FAIL'),p.relative_to(root),f'exit {result.returncode}')
    if result.returncode:
        failed=True
        with tempfile.NamedTemporaryFile(prefix='w05-gitleaks-',suffix='.log',delete=False,mode='w') as out:
            out.write(result.stdout+result.stderr);print('Redacted failure log:',out.name)
sys.exit(int(failed))
