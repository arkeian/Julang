#!/usr/bin/env python3
"""Fetch public skill snapshots, then install only after review and CLI pinning."""
import argparse,json,os,re,shutil,subprocess,sys
from pathlib import Path
KIT=Path(__file__).resolve().parent.parent
REPOS=json.loads((KIT/'skills/repositories.json').read_text())['repositories']
def cmd(args,cwd=None,capture=False):
    return subprocess.run([str(x) for x in args],cwd=cwd,check=True,text=True,stdout=subprocess.PIPE if capture else None,env={**os.environ,'DISABLE_TELEMETRY':'1','DO_NOT_TRACK':'1'}).stdout

def main():
    p=argparse.ArgumentParser(description=__doc__); s=p.add_subparsers(dest='cmd',required=True)
    s.add_parser('list'); s.add_parser('fetch'); a=s.add_parser('install'); a.add_argument('--approve-reviewed',action='store_true',required=True)
    a=p.parse_args()
    if a.cmd=='list':
        for r in REPOS: print('npx skills@latest add '+r)
        print('Convenience commands only. Use pinned reviewed installation for actual execution.'); return
    root=Path(cmd(['git','rev-parse','--show-toplevel'],capture=True).strip())
    common=Path(cmd(['git','rev-parse','--git-common-dir'],capture=True).strip()); common=(Path.cwd()/common).resolve() if not common.is_absolute() else common
    cache=common/'julang-orchestrator'/'skill-review'; cache.mkdir(parents=True,exist_ok=True); file=cache/'review.json'
    if a.cmd=='fetch':
        if file.exists(): raise ValueError('Review manifest already exists; inspect '+str(file)+'; no silent overwrite')
        manifest={'skills_cli_version':'REPLACE_WITH_REVIEWED_EXACT_VERSION','cli_reviewed':False,'repositories':[]}
        for r in REPOS:
            path=cache/r.replace('/','__')
            if not path.exists(): cmd(['git','clone','--depth','1','--no-recurse-submodules','https://github.com/'+r+'.git',path])
            sha=cmd(['git','rev-parse','HEAD'],path,True).strip()
            if cmd(['git','status','--porcelain'],path,True).strip(): raise ValueError('Dirty skill checkout '+r)
            print(r,sha)
            manifest['repositories'].append({'repo':r,'path':str(path),'commit':sha,'reviewed':False,'license':'UNVERIFIED','notes':'Review scripts/hooks/links/network; verify Codex compatibility, stars and Humanizer ranking','skills':['*'] if r=='emilkowalski/skills' else []})
        file.write_text(json.dumps(manifest,indent=2)+'\n'); print('REVIEW before install:',file); return
    if not file.is_file(): raise ValueError('Run fetch first')
    data=json.loads(file.read_text()); ver=data['skills_cli_version']; npx=shutil.which('npx.cmd' if os.name=='nt' else 'npx')
    if not npx or not data.get('cli_reviewed') or not re.fullmatch(r'\d+\.\d+\.\d+(?:[-.][A-Za-z0-9.-]+)?',ver): raise ValueError('Pin reviewed exact Skills CLI version and mark cli_reviewed only after audit')
    entries=data['repositories']
    if [e['repo'] for e in entries]!=REPOS: raise ValueError('Repository manifest differs from requested baseline')
    for e in entries:
        path=Path(e['path']).resolve()
        if path.parent!=cache.resolve() or path.name!=e['repo'].replace('/','__'): raise ValueError('Unexpected review path')
        if not e.get('reviewed') or not e.get('license') or e['license']=='UNVERIFIED' or not e.get('skills'): raise ValueError('Review license and choose actual skills for '+e['repo'])
        if e['repo']=='emilkowalski/skills' and e['skills']!=['*']: raise ValueError('User requested all reviewed Emil skills; record exception explicitly if unavailable')
        if cmd(['git','rev-parse','HEAD'],path,True).strip()!=e['commit'] or cmd(['git','status','--porcelain'],path,True).strip(): raise ValueError('Snapshot changed: '+e['repo'])
        if any(x.is_symlink() for x in path.rglob('*') if '.git' not in x.relative_to(path).parts): raise ValueError('Symlink in skill tree; manual security review/install required: '+e['repo'])
    # The agent must review the npm package, license, integrity and documented flags before marking CLI reviewed.
    helptext=cmd([npx,'--yes','skills@'+ver,'add','--help'],root,True)
    if not all(flag in helptext for flag in ('--agent','--skill','--yes')): raise ValueError('Pinned CLI flags differ; use documented manual install, no guessed flags')
    for e in entries:
        args=[npx,'--yes','skills@'+ver,'add',e['path'],'--agent','codex','--yes']
        # '*' means all discovered skills; otherwise explicit names. CLI supports repeated --skill selections.
        for name in e['skills']: args+=['--skill',name]
        cmd(args,root)
    print('Installation commands succeeded. Verify actual Codex discovery, no global hooks, and run skill evals; no claim of correctness.')
if __name__=='__main__':
    try: main()
    except (OSError,ValueError,KeyError,subprocess.CalledProcessError) as e: print('BLOCKED:',e,file=sys.stderr);sys.exit(1)
