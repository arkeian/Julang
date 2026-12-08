#!/usr/bin/env python3
"""Basic SVG safety/shape metadata check; not a renderer or proof of visual quality."""
import argparse,re,sys,xml.etree.ElementTree as ET
from pathlib import Path

def inspect(p):
    raw=p.read_bytes()
    if len(raw)>8*1024*1024: raise ValueError('SVG exceeds local check size limit')
    if re.search(br'<!\s*(?:DOCTYPE|ENTITY)',raw,re.I): raise ValueError('DOCTYPE/ENTITY forbidden')
    root=ET.fromstring(raw)
    if root.tag.split('}')[-1]!='svg': raise ValueError('Not SVG')
    vb=root.get('viewBox','').replace(',',' ').split()
    if len(vb)!=4 or float(vb[2])<=0 or float(vb[3])<=0: raise ValueError('Missing or invalid viewBox')
    ids=set(); refs=[]; count=0
    for e in root.iter():
        tag=e.tag.split('}')[-1].lower()
        if tag in {'script','foreignobject','iframe','audio','video','style'}: raise ValueError('Unsupported active/style element: '+tag)
        if tag=='path': count+=1
        if 'id' in e.attrib:
            i=e.attrib['id'];
            if i in ids: raise ValueError('Duplicate id '+i)
            ids.add(i)
        for key,v in e.attrib.items():
            name=key.split('}')[-1].lower()
            if name.startswith('on'): raise ValueError('Event attribute '+name)
            if name=='href':
                if not v.startswith('#'): raise ValueError('External/embedded href not allowed')
                refs.append(v[1:])
            for match in re.findall(r'url\(\s*["\']?([^\s)"\']+)',v,re.I):
                if not match.startswith('#'): raise ValueError('External URL')
                refs.append(match[1:])
    if set(refs)-ids: raise ValueError('Unresolved reference(s): '+','.join(sorted(set(refs)-ids)))
    return f'viewBox={" ".join(vb)}, paths={count}, ids={len(ids)}'

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('paths',nargs='+',type=Path);a=p.parse_args();failed=False
    files=[]
    for x in a.paths: files.extend(sorted(x.rglob('*.svg')) if x.is_dir() else [x])
    if not files: print('BLOCKED: no SVGs');return 1
    for f in files:
        try: print('PASS (basic SVG check)',f,inspect(f))
        except (OSError,ValueError,ET.ParseError) as e: print('FAIL',f,e);failed=True
    return int(failed)
if __name__=='__main__': sys.exit(main())
