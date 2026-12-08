#!/usr/bin/env python3
"""Foreground setup entry point. Inspect/fetch/install are deliberately separate approval stages."""
import argparse, subprocess, sys
from pathlib import Path
TOOLS=Path(__file__).resolve().parent

def run(script,*args): subprocess.run([sys.executable,str(TOOLS/script),*args],check=True)
def main():
    p=argparse.ArgumentParser(description=__doc__); p.add_argument('phase',choices=['inspect','fetch-skills','install-reviewed-skills']); p.add_argument('--approve-reviewed',action='store_true'); a=p.parse_args()
    if a.phase=='inspect':
        run('toolchain.py');run('skills.py','list');run('manage.py','doctor');run('manage.py','plan')
    elif a.phase=='fetch-skills': run('skills.py','fetch')
    else:
        if not a.approve_reviewed: p.error('review pinned snapshots and CLI first; --approve-reviewed required')
        run('skills.py','install','--approve-reviewed')
if __name__=='__main__':
    try: main()
    except subprocess.CalledProcessError as e: sys.exit(e.returncode)
