#!/usr/bin/env python3
"""Probe local toolchain; install explicit reviewed Android packages or backend lockfile only on request."""
import argparse, json, os, platform, re, shutil, subprocess, sys
from pathlib import Path

def main():
    p=argparse.ArgumentParser(description=__doc__); p.add_argument('--install-android',action='store_true'); p.add_argument('--sdk-package',action='append',default=[]); p.add_argument('--install-backend',action='store_true'); p.add_argument('--approve-install',action='store_true'); a=p.parse_args()
    print('Host:',platform.platform()); print('Python:',sys.version.split()[0])
    tools={'git':'https://git-scm.com/downloads','node':'https://nodejs.org/en/download','npm':'https://nodejs.org/en/download','java':'https://developer.android.com/build/jdks','sdkmanager':'https://developer.android.com/tools/sdkmanager','adb':'https://developer.android.com/tools/releases/platform-tools','emulator':'https://developer.android.com/studio','codex':'https://developers.openai.com/codex/cli','inkscape':'https://inkscape.org/release/','blender':'https://www.blender.org/download/','glaxnimate':'https://glaxnimate.org/','ffmpeg':'https://ffmpeg.org/download.html','gitleaks':'https://github.com/gitleaks/gitleaks/releases','osv-scanner':'https://github.com/google/osv-scanner/releases','semgrep':'https://semgrep.dev/docs/getting-started/','trivy':'https://trivy.dev/latest/getting-started/installation/','maestro':'https://github.com/mobile-dev-inc/maestro','podman':'https://podman.io/docs/installation','MobSF':'https://github.com/MobSF/Mobile-Security-Framework-MobSF','zap':'https://www.zaproxy.org/download/'}
    for name,url in tools.items(): print(f'{name:16} {shutil.which(name) or "MISSING / verify local installation"} | {url}')
    print('Use official package manager/release after reviewing version, license and checksum. Node >=22.20 required by checked Skills CLI docs; confirm pinned version. JDK must match AGP/Gradle. Do not assume Java source version equals daemon JDK.')
    print('Fedora candidate: dnf info git nodejs java-latest-openjdk-devel inkscape blender ffmpeg-free podman; inspect repository/version before approved install.')
    print('Windows candidate: winget search <tool>; review exact package ID/publisher; install only approved official packages. Android Studio SDK Manager is an alternative.')
    print('Debian/Ubuntu candidate: apt-cache policy git nodejs default-jdk inkscape blender ffmpeg podman; verify versions. No automatic sudo.')
    if (a.install_android or a.install_backend) and not a.approve_install: raise ValueError('Explicit --approve-install required after license/dependency review')
    if a.install_android:
        sdk=shutil.which('sdkmanager.bat' if os.name=='nt' else 'sdkmanager')
        if not sdk: raise ValueError('sdkmanager not on PATH; install official command-line tools first')
        if not a.sdk_package: raise ValueError('Provide verified --sdk-package values from actual Gradle/SDK needs')
        if any(not re.fullmatch(r'[A-Za-z0-9_.;-]+',x) or x.startswith('-') for x in a.sdk_package): raise ValueError('Invalid SDK package')
        # Does not pipe yes into license prompts. Owner handles license acceptance where necessary.
        subprocess.run([sdk,'--install',*a.sdk_package],check=True)
    if a.install_backend:
        b=Path.cwd()/'backend'; npm=shutil.which('npm.cmd' if os.name=='nt' else 'npm')
        if not npm or not (b/'package-lock.json').is_file(): raise ValueError('npm and reviewed lockfile required')
        subprocess.run([npm,'ci'],cwd=b,check=True)
    if a.install_android or a.install_backend: print('Install command completed; run actual build and version checks next.')
if __name__=='__main__':
    try: main()
    except (OSError,ValueError,subprocess.CalledProcessError) as e: print('BLOCKED:',e,file=sys.stderr);sys.exit(1)
