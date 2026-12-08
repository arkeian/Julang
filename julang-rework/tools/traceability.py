#!/usr/bin/env python3
"""Initialize per-package requirement ledgers and check completeness without inventing evidence."""
import argparse,json,re,sys
from pathlib import Path
KIT=Path(__file__).resolve().parent.parent
OWNER={**dict.fromkeys(['M','B','R','G','P','T','A','OPS'],'W00'),**dict.fromkeys(['D','I','AX'],'W01'),**dict.fromkeys(['C','L'],'W02'),**dict.fromkeys(['U','SV'],'W03'),**dict.fromkeys(['MAP','WTH'],'W04'),'PLC':'W05','F':'W06','AI':'W07','3D':'W08',**dict.fromkeys(['SEC','Q','PER','REL','END'],'W09')}
STATUS={'NOT RUN','PASS','FAIL','BLOCKED','SKIPPED','NOT APPLICABLE'}
def index():
    out={}
    for i,body in re.findall(r'^- \[([A-Z0-9]+)\] (.+)$',(KIT/'MASTER_PROMPT.md').read_text(),re.M):
        prefix=re.sub(r'\d+$','',i)
        if i in out: raise ValueError('Duplicate '+i)
        out[i]={'id':i,'requirement':body,'owner':OWNER[prefix]}
    return out

def path(root,package):return root/'docs/julang/packages'/package/'requirements.json'
def main():
    p=argparse.ArgumentParser(description=__doc__);sub=p.add_subparsers(dest='cmd',required=True)
    init=sub.add_parser('init');init.add_argument('package',choices=sorted(set(OWNER.values())))
    report=sub.add_parser('report');report.add_argument('--strict',action='store_true')
    sub.add_parser('index')
    a=p.parse_args();root=Path.cwd().resolve();items=index()
    if a.cmd=='index':print(json.dumps(list(items.values()),indent=2,ensure_ascii=False));return 0
    if a.cmd=='init':
        file=path(root,a.package)
        if file.exists():raise ValueError('Ledger exists; preserve and update, do not overwrite')
        file.parent.mkdir(parents=True,exist_ok=True)
        file.write_text(json.dumps([{'id':i,'status':'NOT RUN','evidence':[],'notes':'','decision':''} for i,x in items.items() if x['owner']==a.package],indent=2)+'\n')
        print('Initialized',file,'— no tests claimed');return 0
    found={};problems=[];counts={s:0 for s in STATUS}
    for pkg in sorted(set(OWNER.values())):
        f=path(root,pkg)
        if not f.exists():problems.append('Missing ledger '+pkg);continue
        for row in json.loads(f.read_text()):
            i=row['id'];s=row['status']
            if i in found or i not in items or items[i]['owner']!=pkg or s not in STATUS:
                problems.append('Invalid/duplicate/wrong owner requirement '+i+' in '+pkg);continue
            found[i]=row;counts[s]+=1
            if s in {'PASS','NOT APPLICABLE'}:
                ev=row.get('evidence',[])
                if not isinstance(ev,list) or not ev:problems.append(i+' has no evidence index')
                else:
                    for x in ev:
                        e=(root/x).resolve()
                        if not e.is_relative_to(root) or not e.is_file():problems.append(i+' missing/unsafe evidence path '+str(x))
                if s=='NOT APPLICABLE' and not row.get('decision','').strip():problems.append(i+' missing approved applicability decision')
            if a.strict and s not in {'PASS','NOT APPLICABLE'}:problems.append(i+' unresolved: '+s)
    for i in items.keys()-found.keys():problems.append('Missing '+i)
    print('Requirement counts:',json.dumps(counts,sort_keys=True),'total',len(items),'recorded',len(found))
    for x in problems:print('BLOCKED:',x)
    print('Traceability check only; evidence quality and applicability require independent review.')
    return int(bool(problems)) if a.strict else 0
if __name__=='__main__':
    try:sys.exit(main())
    except (OSError,ValueError,KeyError,TypeError) as e:print('BLOCKED:',e,file=sys.stderr);sys.exit(1)
