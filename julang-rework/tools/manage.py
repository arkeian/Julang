#!/usr/bin/env python3
"""Local foreground worktree coordinator. No publishing, auto-conflict resolution or sandbox bypass."""
import argparse, concurrent.futures, copy, fnmatch, hashlib, json, os, pathlib, shutil, subprocess, sys, time
from pathlib import Path
KIT=Path(__file__).resolve().parent.parent

def call(args,cwd=None,**kw):
    return subprocess.run([str(x) for x in args],cwd=cwd,check=True,**kw)
def git(cwd,*args):
    return call(['git',*args],cwd,stdout=subprocess.PIPE).stdout.decode('utf-8','surrogateescape').strip()
def git_bytes(cwd,*args):
    return call(['git',*args],cwd,stdout=subprocess.PIPE).stdout

def manifest():
    data=json.loads((KIT/'contracts/packages.json').read_text())
    pkgs={p['id']:p for p in data['packages']}
    if len(pkgs)!=len(data['packages']): raise ValueError('duplicate package IDs')
    visited=set(); active=set()
    def visit(i):
        if i in active: raise ValueError('cyclic dependencies')
        if i in visited: return
        active.add(i)
        for d in pkgs[i]['depends']: visit(d)
        active.remove(i); visited.add(i)
    for i in pkgs: visit(i)
    return pkgs

def matches(path,patterns): return any(fnmatch.fnmatchcase(path,p) for p in patterns)
def review_ok(text,sha):
    lines=[x.strip() for x in text.splitlines()]
    return lines.count('COMMIT: '+sha)==1 and [x for x in lines if x.startswith('VERDICT:')]==['VERDICT: PASS']

def input_dir(): return Path(os.environ.get('JULANG_INPUTS',str(KIT/'inputs'))).expanduser().resolve()
def check_inputs():
    inputs=json.loads((KIT/'contracts/inputs.json').read_text()); d=input_dir(); ok=True
    for name,sha in inputs.items():
        p=d/name
        if not p.is_file(): print('MISSING INPUT',p); ok=False; continue
        digest=hashlib.file_digest(p.open('rb'),'sha256').hexdigest() if sys.version_info >= (3,11) else hashlib.sha256(p.read_bytes()).hexdigest()
        print(('OK' if digest==sha else 'HASH MISMATCH'),name)
        ok &= digest==sha
    return ok

class Manager:
    def __init__(self):
        self.root=Path(git(Path.cwd(),'rev-parse','--show-toplevel')).resolve()
        if self.root/'julang-rework' != KIT: raise ValueError('Run from checkout containing julang-rework/ at its root')
        common=Path(git(self.root,'rev-parse','--git-common-dir'))
        if not common.is_absolute(): common=self.root/common
        self.state_dir=common.resolve()/'julang-orchestrator'; self.state_dir.mkdir(parents=True,exist_ok=True)
        self.state_file=self.state_dir/'state.json'; self.pkgs=manifest()
        self.state=json.loads(self.state_file.read_text()) if self.state_file.exists() else {'integration_branch':None,'packages':{}}
        self.branch_root=self.root.parent/('.julang-worktrees-'+self.root.name)
    def save(self):
        tmp=self.state_file.with_suffix('.tmp'); tmp.write_text(json.dumps(self.state,indent=2)+'\n'); tmp.replace(self.state_file)
    def require(self):
        if not self.state['integration_branch']: raise ValueError('Run init on a dedicated integration branch first')
        if git(self.root,'branch','--show-current')!=self.state['integration_branch']: raise ValueError('Switch to recorded integration branch')
    def clean(self):
        self.require()
        if git(self.root,'status','--porcelain'): raise ValueError('Integration checkout is dirty; resolve/commit explicitly before proceeding')
    def init(self):
        if self.state['integration_branch']: raise ValueError('Already initialized; use status')
        if git(self.root,'status','--porcelain'): raise ValueError('Commit clean baseline and kit first')
        b=git(self.root,'branch','--show-current')
        if not b or b in ('main','master','production','release'): raise ValueError('Use dedicated integration branch, not main/master/production/release')
        if not check_inputs(): raise ValueError('Private input missing/mismatched; resolve before dispatch')
        self.state.update(integration_branch=b,baseline=git(self.root,'rev-parse','HEAD')); self.save(); print('Initialized',b)
    def status(self):
        for i,p in self.pkgs.items():
            s=self.state['packages'].get(i,{}); print(i,s.get('status','pending'),p['title'],s.get('path',''))
    def ready(self):
        return [i for i,p in self.pkgs.items() if self.state['packages'].get(i,{}).get('status','pending') in ('pending','prepared') and all(self.state['packages'].get(d,{}).get('status')=='integrated' for d in p['depends'])]
    def plan(self):
        for i,p in self.pkgs.items(): print(i,'<-',', '.join(p['depends']) or '(none)',':',p['title'])
        print('Start with W00; use at most 2 parallel workers initially. Device access and merges serialized.')
    def entry(self,i):
        if i not in self.pkgs: raise ValueError('Unknown package '+i)
        return self.state['packages'].get(i)
    def prepare(self,i):
        self.clean()
        s=self.entry(i)
        if s:
            if s['status']=='prepared': print(i,s['path']); return
            raise ValueError(f'{i} already {s["status"]}; use status/reopen as appropriate')
        if i not in self.ready(): raise ValueError(i+' prerequisites not integrated')
        self.branch_root.mkdir(parents=True,exist_ok=True)
        path=self.branch_root/i; branch='julang-rework/'+i
        if path.exists(): raise ValueError('Existing worktree path: '+str(path))
        base=git(self.root,'rev-parse','HEAD')
        call(['git','worktree','add','-b',branch,path,base],self.root)
        self.state['packages'][i]=dict(path=str(path),branch=branch,base=base,expected_head=base,status='prepared'); self.save(); print(i,path)
    def worker_prompt(self,i,s):
        return (f'Execute package {i} in THIS worktree, base {s["base"]}. Read julang-rework/MASTER_PROMPT.md, contracts/PROTOCOL.md and {self.pkgs[i]["prompt"]} under julang-rework/. Private inputs at {input_dir()}; read only when needed, do not upload or copy personal data. Use local reviewed skills if discoverable; do not install global tools or change credentials/permissions. Own only these patterns: '+', '.join(self.pkgs[i]['owned'])+'. Do not commit or merge. Create docs/julang/packages/'+i+'/HANDOFF.md with real test/evidence and blockers. Follow package gate.\n\n'+(KIT/self.pkgs[i]['prompt']).read_text())
    def cli(self):
        if not shutil.which('codex'): raise ValueError('Codex CLI missing; use manual worktree mode')
        h=call(['codex','exec','--help'],self.root,stdout=subprocess.PIPE,stderr=subprocess.STDOUT).stdout.decode(errors='replace')
        if '--sandbox' not in h: raise ValueError('Installed Codex CLI flags differ; consult official CLI docs, use manual mode')
    def run_one(self,i,s):
        path=Path(s['path']); log=self.state_dir/(i+'-worker.log')
        if git(path,'rev-parse','HEAD')!=s['expected_head']: raise ValueError(i+' unexpected worker commit; coordinator must inspect')
        with log.open('a',encoding='utf-8') as f:
            f.write('\n--- worker launch '+time.strftime('%Y-%m-%d %H:%M:%S')+' ---\n'); f.flush()
            result=subprocess.run(['codex','exec','--sandbox','workspace-write','-'],cwd=path,input=self.worker_prompt(i,s),text=True,stdout=f,stderr=subprocess.STDOUT)
        return i,result.returncode,log
    def run_many(self,ids,jobs):
        self.clean(); self.cli()
        if not ids: print('No pending ready package'); return
        for i in ids:
            if not self.entry(i): self.prepare(i)
            if self.entry(i)['status'] not in ('prepared','ran'): raise ValueError('Cannot run '+i+' in current state')
        launched={i:copy.deepcopy(self.entry(i)) for i in ids}
        identity={k:self.state.get(k) for k in ('integration_branch','baseline')}
        with concurrent.futures.ThreadPoolExecutor(max_workers=jobs) as ex:
            futures=[ex.submit(self.run_one,i,copy.deepcopy(launched[i])) for i in ids]
            failed=False; conflicts=[]
            for f in concurrent.futures.as_completed(futures):
                i,rc,log=f.result()
                # A worker can run for hours. Preserve unrelated state written by another
                # local coordinator; never overwrite an intervening seal/review of this worker.
                latest=json.loads(self.state_file.read_text())
                if any(latest.get(k)!=v for k,v in identity.items()):
                    conflicts.append('Coordinator integration identity changed while worker ran; inspect state and logs'); continue
                if latest['packages'].get(i)!=launched[i]:
                    conflicts.append(i+' state changed while worker ran; inspect state and logs, no automatic overwrite'); continue
                self.state=latest
                s=self.entry(i); s['worker_exit']=rc; s['status']='ran' if rc==0 else 'prepared'; self.save(); print(i,'exit',rc,'log',log); failed|=rc!=0
        if conflicts: raise ValueError('; '.join(conflicts))
        if failed: raise ValueError('One or more workers stopped; inspect logs and resume, no auto-seal')
    def scope(self,i,s):
        path=Path(s['path']); base=s['base']
        names=set(git_bytes(path,'diff','--name-only','--no-renames','-z',base,'--').decode('utf-8','surrogateescape').split('\0'))
        names.update(git_bytes(path,'ls-files','--others','--exclude-standard','-z').decode('utf-8','surrogateescape').split('\0')); names.discard('')
        bad=sorted(n for n in names if not matches(n,self.pkgs[i]['owned']))
        if bad: raise ValueError('Outside owned paths:\n'+'\n'.join(bad))
        # Only prevent staging additions/changes; deleting an existing unsafe file is legitimate.
        sensitive=[]
        for n in names:
            f=Path(n); name=f.name.lower()
            if not (path/f).exists(): continue
            if (name in {'local.properties','google-services.json','julang-main.zip','its-now-main.zip'} or (name.startswith('.env') and name not in {'.env.example','.env.sample','.env.template'}) or f.suffix.lower() in {'.jks','.keystore','.p12','.pfx','.key'}): sensitive.append(n)
        if sensitive: raise ValueError('Potential secret/private input in changed paths (inspect; no automatic staging):\n'+'\n'.join(sorted(sensitive)))
        return names
    def smoke(self,path,i,label,final=False):
        script=path/'julang-rework/tools/verify.py'
        args=[sys.executable,script,'--secrets']
        if self.pkgs[i]['backend_required']: args+=['--backend']
        # The coordinator must separately review exact lockfile/scripts; opt-in is scoped to this invocation.
        if os.environ.get('JULANG_APPROVE_NPM_CI')=='1': args+=['--install-reviewed-backend']
        if final: args+=['--strict','--device','--security','--backend']
        log=self.state_dir/f'{i}-{label}.log'
        with log.open('w',encoding='utf-8') as f:
            r=subprocess.run([str(x) for x in args],cwd=path,stdout=f,stderr=subprocess.STDOUT)
        print('Smoke',i,label,'exit',r.returncode,log)
        if r.returncode: raise ValueError('Verification failed; inspect log, no automatic pass')
    def seal(self,i):
        self.clean(); s=self.entry(i)
        if not s or s['status'] not in ('prepared','ran'): raise ValueError('Prepare/run first or reopen')
        path=Path(s['path'])
        if git(path,'rev-parse','HEAD')!=s['expected_head']: raise ValueError('Worker made unauthorized commit; inspect and reconcile explicitly')
        if not (path/'docs/julang/packages'/i/'HANDOFF.md').is_file(): raise ValueError('Missing package handoff')
        names=self.scope(i,s)
        if not names: raise ValueError('No package changes')
        self.smoke(path,i,'seal',final=i=='W09'); self.scope(i,s)
        if git(path,'status','--porcelain'):
            call(['git','add','-A'],path); call(['git','diff','--cached','--check'],path)
            call(['git','commit','-m',f'Julang rework {i}: {self.pkgs[i]["title"]}'],path)
        sha=git(path,'rev-parse','HEAD')
        if sha==s['base']: raise ValueError('No committed package changes')
        s.update(status='sealed',sealed=sha,expected_head=sha); s.pop('review',None); self.save(); print(i,'sealed',sha)
    def check_sealed(self,i,s):
        if not s or s['status'] not in ('sealed','reviewed'): raise ValueError('Seal package first')
        path=Path(s['path'])
        if git(path,'rev-parse','HEAD')!=s['sealed'] or git(path,'status','--porcelain'): raise ValueError('Sealed branch changed or dirty; reopen/reseal')
        self.scope(i,s); return path
    def record_review(self,i,review):
        self.clean(); s=self.entry(i); self.check_sealed(i,s)
        text=Path(review).read_text(encoding='utf-8')
        if not review_ok(text,s['sealed']): raise ValueError('Review must contain exact COMMIT and one VERDICT: PASS; fix failures or blockers')
        dest=self.state_dir/(i+'-accepted-review.md'); dest.write_text(text,encoding='utf-8')
        s.update(status='reviewed',review=str(dest),review_sha=hashlib.sha256(dest.read_bytes()).hexdigest()); self.save(); print('Recorded review',dest)
    def review(self,i):
        self.clean(); self.cli(); s=self.entry(i); path=self.check_sealed(i,s)
        prompt=(KIT/'prompts/REVIEW.md').read_text()+f'\nReview {i}. Base {s["base"]}, exact sealed commit {s["sealed"]}. Smoke log {self.state_dir/(i+"-seal.log")}. Read actual handoff and package brief.\n'
        dest=self.state_dir/(i+'-review-output.md'); log=self.state_dir/(i+'-review-stderr.log')
        with dest.open('w',encoding='utf-8') as f,log.open('w',encoding='utf-8') as err:
            r=subprocess.run(['codex','exec','--sandbox','read-only','-'],cwd=path,input=prompt,text=True,stdout=f,stderr=err)
        print('Independent review',dest,'exit',r.returncode)
        if r.returncode: raise ValueError('Review execution failed')
        self.record_review(i,dest)
    def reopen(self,i):
        self.clean(); s=self.entry(i)
        if not s or s['status'] not in ('sealed','reviewed','ran','prepared'): raise ValueError('Cannot reopen integrated/missing package')
        path=Path(s['path'])
        if git(path,'rev-parse','HEAD')!=s['expected_head']: raise ValueError('Unexpected commit; reconcile manually')
        s['status']='prepared'; s.pop('sealed',None); s.pop('review',None); s.pop('review_sha',None); self.save(); print('Reopened; previous approval invalidated',i)
    def integrate(self,i):
        self.clean(); s=self.entry(i); self.check_sealed(i,s)
        if s['status']!='reviewed': raise ValueError('Independent PASS review required')
        if not all(self.entry(d) and self.entry(d)['status']=='integrated' for d in self.pkgs[i]['depends']): raise ValueError('Dependencies not integrated')
        review=Path(s['review'])
        if hashlib.sha256(review.read_bytes()).hexdigest()!=s['review_sha'] or not review_ok(review.read_text(),s['sealed']): raise ValueError('Review changed')
        # Fail closed on conflicts; never choose a side or auto-abort.
        call(['git','merge','--no-ff','--no-commit',s['sealed']],self.root)
        self.smoke(self.root,i,'integration',final=i=='W09')
        call(['git','diff','--cached','--check'],self.root)
        if git_bytes(self.root,'diff','--name-only','-z'): raise ValueError('Smoke generated unstaged tracked modifications; inspect merge, no auto-commit')
        if git_bytes(self.root,'ls-files','--others','--exclude-standard','-z'): raise ValueError('Smoke generated untracked files; inspect merge, no auto-commit')
        call(['git','commit','-m',f'Integrate {i} reviewed {s["sealed"][:12]}'],self.root)
        s.update(status='integrated',integrated=git(self.root,'rev-parse','HEAD')); self.save(); print('Integrated',i,s['integrated'])

def doctor():
    print('Python',sys.version.split()[0]); print('Kit',KIT)
    for t in ['git','node','npm','npx','java','sdkmanager','adb','emulator','codex','inkscape','blender','ffmpeg','gitleaks','osv-scanner','trivy','semgrep','maestro']:
        print(t,shutil.which(t) or 'NOT ON PATH')
    print('ANDROID_HOME/SDK_ROOT',os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or 'not set')
    ok=check_inputs(); print('Input check', 'PASS' if ok else 'BLOCKED'); return 0 if ok else 1

def main():
    ap=argparse.ArgumentParser(description=__doc__); sub=ap.add_subparsers(dest='cmd',required=True)
    for c in ('doctor','plan','init','status','ready'): sub.add_parser(c)
    for c in ('prepare','run','seal','review','reopen','integrate'):
        q=sub.add_parser(c); q.add_argument('package')
    q=sub.add_parser('record-review'); q.add_argument('package'); q.add_argument('file')
    for c in ('run-ready','cycle'):
        q=sub.add_parser(c); q.add_argument('--jobs',type=int,default=2,choices=range(1,5))
    a=ap.parse_args()
    if a.cmd=='doctor': return doctor()
    if a.cmd=='plan':
        for i,p in manifest().items(): print(i,'<-',', '.join(p['depends']) or '(none)',':',p['title'])
        return 0
    m=Manager()
    if a.cmd=='status': m.status(); return 0
    if a.cmd=='ready': m.require(); print('\n'.join(m.ready()) or 'No new ready packages; inspect pending/reviewed work'); return 0
    lock=m.state_dir/'coordinator.lock'
    try:
        fd=os.open(lock,os.O_CREAT|os.O_EXCL|os.O_WRONLY,0o600)
    except FileExistsError: raise ValueError('Another coordinator invocation or stale lock: '+str(lock)+'; verify no active process before manually removing')
    try:
        with os.fdopen(fd,'w') as f: f.write(str(os.getpid())+'\n')
        # Reload after acquiring lock to prevent lost state.
        if m.state_file.exists(): m.state=json.loads(m.state_file.read_text())
        if a.cmd=='init': m.init()
        elif a.cmd=='run': m.run_many([a.package],1)
        elif a.cmd in ('run-ready','cycle'):
            ids=m.ready()[:a.jobs]; m.run_many(ids,a.jobs)
            if a.cmd=='cycle':
                for i in ids:
                    m.seal(i); m.review(i)
                print('Coordinator: inspect review/evidence and invoke integrate for each accepted package; no automatic merge.')
        elif a.cmd=='record-review': m.record_review(a.package,a.file)
        else: getattr(m,a.cmd)(a.package)
    finally:
        lock.unlink(missing_ok=True)
    return 0

if __name__=='__main__':
    try: sys.exit(main())
    except (ValueError, OSError, subprocess.CalledProcessError, KeyError) as e:
        print('BLOCKED:',e,file=sys.stderr); sys.exit(1)
