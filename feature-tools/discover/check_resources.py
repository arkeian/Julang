#!/usr/bin/env python3
"""Compile/link W05 resources with the installed SDK; no Gradle, downloads or APK claim."""
import pathlib, shutil, subprocess, tempfile, xml.etree.ElementTree as ET, argparse
p=argparse.ArgumentParser(description=__doc__)
p.add_argument('--java-output',type=pathlib.Path,help='Optional generated owned-resource R.java destination for a narrow signature check')
args=p.parse_args()
root=pathlib.Path(__file__).resolve().parents[2]
sdk=pathlib.Path.home()/'Android/Sdk'
aapt=sdk/'build-tools/36.0.0/aapt2'
with tempfile.TemporaryDirectory(prefix='w05-resources-') as folder:
    temp=pathlib.Path(folder);res=temp/'res'
    for p in (root/'app/src/main/res').rglob('*'):
        if p.is_file() and p.name.startswith(('rw_discover_','rw_reviews_','rw_places_')):
            dest=res/p.parent.name/p.name;dest.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(p,dest)
    # Exact existing W01 dependencies, not substitutes or copied Gradle caches.
    colors=res/'values/rw_design_colors.xml';colors.parent.mkdir(parents=True,exist_ok=True)
    shutil.copyfile(root/'app/src/main/res/values/rw_design_colors.xml',colors)
    for font in ['quicksand_bold.ttf','quicksand_medium.ttf']:
        dest=res/'font'/font;dest.parent.mkdir(exist_ok=True);shutil.copyfile(root/'app/src/main/res/font'/font,dest)
    manifest=temp/'AndroidManifest.xml'
    manifest.write_text('<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.julang"><uses-sdk android:minSdkVersion="24" android:targetSdkVersion="37"/><application/></manifest>')
    subprocess.run([str(aapt),'compile','--dir',str(res),'-o',str(temp/'compiled.zip')],check=True)
    subprocess.run([str(aapt),'link','--manifest',str(manifest),'-I',str(sdk/'platforms/android-37.0/android.jar'),'--java',str(temp/'java'),'-o',str(temp/'owned.ap_'),str(temp/'compiled.zip')],check=True)
    if args.java_output:
        args.java_output.mkdir(parents=True,exist_ok=True)
        shutil.copyfile(temp/'java/com/example/julang/R.java',args.java_output/'R.java')
    print('PASS: W05 values/vector resources compile and link with real W01 colors/fonts, minSdk 24. Not a full APK/lint/device result.')
