#!/usr/bin/env python3
"""Kit-level synthetic tests. Never runs Codex, installs dependencies or claims Android results."""
import hashlib,json,os,re,shutil,subprocess,sys,tempfile
from pathlib import Path
KIT=Path(__file__).resolve().parent.parent

def main():
    master=(KIT/'MASTER_PROMPT.md').read_text(); lines=master.splitlines(); ids=re.findall(r'^- \[([A-Z0-9]+)\]',master,re.M)
    assert 600<=len(lines)<=1000, len(lines)
    assert len(ids)>=600 and len(ids)==len(set(ids)), (len(ids),len(set(ids)))
    pkgs=json.loads((KIT/'contracts/packages.json').read_text())['packages']; assert len(pkgs)==10
    assert all((KIT/p['prompt']).is_file() for p in pkgs)
    print('PASS master line count, unique requirement IDs, package prompts',len(lines),len(ids))
    for f in (KIT/'tools').glob('*.py'): compile(f.read_text(),str(f),'exec')
    print('PASS Python syntax')
    if not shutil.which('git'): raise RuntimeError('Git needed for synthetic test')
    with tempfile.TemporaryDirectory(prefix='julang-kit-test-') as tmp:
        temp=Path(tmp); repo=temp/'repo';repo.mkdir();copy=repo/'julang-rework';shutil.copytree(KIT,copy,ignore=shutil.ignore_patterns('__pycache__','inputs'))
        inputs=temp/'fake-inputs';inputs.mkdir(); hashes={}
        for name in json.loads((copy/'contracts/inputs.json').read_text()):
            f=inputs/name; f.write_text('SYNTHETIC TEST FIXTURE ONLY '+name);hashes[name]=hashlib.sha256(f.read_bytes()).hexdigest()
        (copy/'contracts/inputs.json').write_text(json.dumps(hashes))
        # A fake smoke program is used ONLY in this disposable fixture repo to test control flow.
        (copy/'tools/verify.py').write_text('from pathlib import Path\nimport sys\nprint("SYNTHETIC ORCHESTRATION TEST ONLY; NOT ANDROID TEST")\nsys.exit(9 if Path("fixtures/design/fail.flag").exists() else 0)\n')
        env={**os.environ,'JULANG_INPUTS':str(inputs),'GIT_CONFIG_NOSYSTEM':'1','GIT_CONFIG_GLOBAL':os.devnull}
        def run(args,cwd=repo,ok=True):
            r=subprocess.run([str(x) for x in args],cwd=cwd,env=env,capture_output=True,text=True)
            if (r.returncode==0)!=ok: raise AssertionError((args,r.returncode,r.stdout,r.stderr))
            return r.stdout+r.stderr
        def manage(*args,ok=True): return run([sys.executable,copy/'tools/manage.py',*args],ok=ok)
        run(['git','init','-b','julang/rework-integration']);run(['git','config','user.name','Synthetic test']);run(['git','config','user.email','test@example.invalid'])
        run(['git','add','-A']);run(['git','commit','-m','Synthetic baseline'])
        manage('doctor');manage('init');assert 'W00' in manage('ready');manage('prepare','W01',ok=False);manage('prepare','W00')
        wt=temp/'.julang-worktrees-repo'/'W00'; hand=wt/'docs/julang/packages/W00/HANDOFF.md';hand.parent.mkdir(parents=True);hand.write_text('Synthetic test handoff only\n')
        (wt/'local.properties').write_text('synthetic key file'); assert 'Potential secret' in manage('seal','W00',ok=False);(wt/'local.properties').unlink()
        manage('seal','W00');sha=run(['git','rev-parse','HEAD'],wt).strip();review=temp/'review.md';review.write_text('COMMIT: wrong\nVERDICT: PASS\n');manage('record-review','W00',review,ok=False)
        review.write_text('COMMIT: '+sha+'\nVERDICT: FAIL\n');manage('record-review','W00',review,ok=False)
        review.write_text('COMMIT: '+sha+'\nSynthetic test review only\nVERDICT: PASS\n');manage('record-review','W00',review);manage('integrate','W00')
        ready=manage('ready');assert all(x in ready for x in ('W01','W03','W08')) and 'W07' not in ready
        print('PASS synthetic dependency gate, prepare, secret filename rejection, seal, wrong-SHA/fail rejection, review and integrate')
        manage('prepare','W01');manage('prepare','W03');wt=temp/'.julang-worktrees-repo'/'W01';hand=wt/'docs/julang/packages/W01/HANDOFF.md';hand.parent.mkdir(parents=True);hand.write_text('Synthetic test handoff only\n')
        (wt/'foreign.txt').write_text('out of scope');assert 'Outside owned paths' in manage('seal','W01',ok=False);(wt/'foreign.txt').unlink()
        flag=wt/'fixtures/design/fail.flag';flag.parent.mkdir(parents=True);flag.write_text('synthetic failure');assert 'Verification failed' in manage('seal','W01',ok=False);flag.unlink();manage('seal','W01')
        sha=run(['git','rev-parse','HEAD'],wt).strip();review.write_text('COMMIT: '+sha+'\nSynthetic review only\nVERDICT: PASS\n');manage('record-review','W01',review);manage('reopen','W01');manage('integrate','W01',ok=False)
        print('PASS synthetic concurrent worktree preparation, scope rejection, smoke failure, reopen invalidation')
    print('All kit self-tests passed. Android builds, Codex execution, scanner installation, device tests and actual app implementation were NOT tested.')
if __name__=='__main__': main()
