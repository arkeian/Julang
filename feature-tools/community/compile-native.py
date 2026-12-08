#!/usr/bin/env python3
"""Java source/type probe against cached Android libraries; not an APK/Gradle/device gate."""
from pathlib import Path
import tempfile,subprocess,xml.etree.ElementTree as ET,re,os
root=Path(__file__).resolve().parents[2]
sdk=Path('/home/fedora/Android/Sdk')
cache=Path('/home/fedora/.gradle/caches')
# Read classes in place. Never duplicate Gradle caches or resolve dependencies.
jars=list((cache/'9.5.0/transforms').glob('*/transformed/*/jars/classes.jar'))
for group in ['com.google.code.gson','org.jetbrains.kotlin','androidx.annotation','junit','org.hamcrest']:
 jars.extend((cache/'modules-2/files-2.1'/group).glob('**/*.jar'))
for group in (cache/'modules-2/files-2.1').glob('androidx.*'):
 jars.extend(group.glob('**/*.jar'))
resources={}
for p in (root/'app/src/main/res').glob('*/*'):
 if not p.is_file():continue
 kind=p.parent.name.split('-')[0]
 if kind=='values' and p.suffix=='.xml':
  tree=ET.parse(p)
  for e in tree.getroot():
   if e.get('name'):resources.setdefault('array' if e.tag.endswith('-array') else e.tag,set()).add(e.get('name').replace('.','_'))
 elif kind!='values':resources.setdefault(kind,set()).add(p.name.split('.')[0])
 if p.suffix=='.xml':
  resources.setdefault('id',set()).update(re.findall(r'@\+id/([A-Za-z0-9_]+)',p.read_text()))
with tempfile.TemporaryDirectory(prefix='w06-native-',dir='/tmp') as temp:
 d=Path(temp);r=d/'com/example/julang/R.java';r.parent.mkdir(parents=True)
 # R stand-in contains only real resource names. aapt2/Gradle remains mandatory.
 r.write_text('package com.example.julang; public final class R {'+''.join('public static final class '+kind+' {'+''.join('public static final int '+name+'='+str(i+1)+';' for i,name in enumerate(sorted(names)) if re.fullmatch(r'[a-zA-Z_][a-zA-Z0-9_]*',name))+'}' for kind,names in resources.items() if kind not in ['declare-styleable','item','public'])+'}')
 sources=list((root/'app/src/main/java/com/example/julang/rework/community').glob('*.java'))
 sources.extend((root/'app/src/androidTest/java/com/example/julang/rework/community').glob('*.java'))
 cp=os.pathsep.join(map(str,[sdk/'platforms/android-37.0/android.jar',*jars]))
 command=['javac','--release','11','-cp',cp,'-sourcepath',str(root/'app/src/main/java')+os.pathsep+str(d),'-d',str(d/'classes'),str(r),*map(str,sources)]
 result=subprocess.run(command,cwd=root)
 print('Native Java source/type probe exit:',result.returncode,'; no APK or device was produced.')
 raise SystemExit(result.returncode)
