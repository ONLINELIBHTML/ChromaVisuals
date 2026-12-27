#!/usr/bin/env python3
"""Offline, sandboxed-by-ephemeral-game-directory JVM fixture; Gson jar supplied by the build."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory
import argparse, os, subprocess

def main():
    p=argparse.ArgumentParser()
    p.add_argument('--gson', type=Path, required=True)
    here=Path(__file__).resolve().parent
    p.add_argument('--root', type=Path, default=here.parents[2])
    p.add_argument('--case', choices=['remove','block','send403','send401','poll401','badack','send503','recovery','outage','store503','disablefail','sharefail'])
    a=p.parse_args()
    production=a.root.resolve()/'src/main/java/net/developer/chromavisuals/friends'
    with TemporaryDirectory(prefix='cv-social-check-') as temp:
        jar=a.gson.resolve()
        sources=[*sorted(here.glob('*.java')),*(production/(n+'.java') for n in ['SocialClient','SocialCredentials','SocialHttp','SyncSchedule'])]
        subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-cp',str(jar),'-d',temp,*map(str,sources)],check=True)
        def run(case):
            suite='SocialStatusChecks' if case in ['store503','disablefail','sharefail'] else 'SocialRecoveryChecks' if case in ['recovery','outage'] else 'SocialFailureChecks'
            subprocess.run(['java','-cp',os.pathsep.join([temp,str(jar)]),'net.developer.chromavisuals.friends.'+suite,case],check=True,timeout=50)
        with ThreadPoolExecutor(max_workers=3) as pool:
            list(pool.map(run,[a.case] if a.case else ['remove','block','send403','send401','poll401','badack','send503','recovery','outage','store503','disablefail','sharefail']))

if __name__=='__main__':
    main()
