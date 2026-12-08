#!/usr/bin/env python3
"""Focused JUnit fallback using already installed dependencies, no downloads."""
import pathlib, subprocess, tempfile
root = pathlib.Path(__file__).resolve().parents[2]
cache = pathlib.Path.home()/'.gradle/caches/modules-2/files-2.1'
def jar(group, name, version):
    return next(p for p in (cache/group/name/version).rglob('*.jar') if not p.name.endswith(('-sources.jar','-javadoc.jar')))
cp = ':'.join(str(jar(*x)) for x in [('junit','junit','4.13.2'),('org.hamcrest','hamcrest-core','1.3'),('com.google.code.gson','gson','2.13.2')])
main = root/'app/src/main/java/com/example/julang/rework'
tests = root/'app/src/test/java/com/example/julang/rework'
sources = list((main/'core/contracts').glob('*.java')) + list((main/'shell').glob('Rework*.java')) + [main/'map/PlaceCatalogSource.java']
sources += [p for folder in ['places','discover','reviews'] for p in (main/folder).glob('*.java') if not p.name.startswith(('Android','Rework','LocalImage','PlaceIllustration')) and p.name != 'HttpPlacesClient.java']
test_files = [p for f in ['places','discover','reviews'] for p in (tests/f).glob('*Test.java')]
with tempfile.TemporaryDirectory(prefix='w05-jvm-') as d:
    subprocess.run(['javac','--release','11','-cp',cp,'-d',d,*map(str,sources+test_files)],check=True,cwd=root)
    names = ['com.example.julang.rework.'+str(p.relative_to(tests).with_suffix('')).replace('/','.') for p in test_files]
    subprocess.run(['java','-cp',d+':'+cp,'org.junit.runner.JUnitCore',*names],check=True,cwd=root)
