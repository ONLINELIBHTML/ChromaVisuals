#!/usr/bin/env python3
"""Offline, sandboxed-by-ephemeral-game-directory JVM fixture; Gson jar supplied by the build."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory
import argparse, os, subprocess

SUITES = {
    'RegionalTransportChecks': ['gate-causes','gate-refused','gate-tls','gate-html401','gate-json-type','gate-extra','gate-badjson','gate-duplicate','gate-html403','gate-intercept','gate-large','gate-redirect','gate-throttle','gate-throttle-large','gate-auth'],
    'SocialFailureChecks': ['remove','block','send403','send401','poll401','badack','send503'],
    'SocialRecoveryChecks': ['recovery','outage'],
    'SocialStatusChecks': ['store503','disablefail','sharefail'],
    'IndependentCooldownChecks': ['reg-429','reg-date','reg-validation','reg-503','dm-503','dm-timeout'],
    'IndependentSessionPauseChecks': ['auth-cycle-same','auth-cycle-cross'],
    'IndependentLateFailureChecks': ['auth-inflight-same','auth-inflight-cross'],
    'IndependentReconnectChecks': ['inflight-same-success','inflight-same-failure','inflight-cross-success','inflight-cross-failure','inflight-cross-off'],
}
CASE_SUITE = {case: suite for suite, cases in SUITES.items() for case in cases}

def main():
    p=argparse.ArgumentParser()
    p.add_argument('--gson', type=Path, required=True)
    here=Path(__file__).resolve().parent
    p.add_argument('--root', type=Path, default=here.parents[2])
    p.add_argument('--case', choices=CASE_SUITE)
    a=p.parse_args()
    production=a.root.resolve()/'src/main/java/net/developer/chromavisuals/friends'
    with TemporaryDirectory(prefix='cv-social-check-') as temp:
        jar=a.gson.resolve()
        sources=[*sorted(here.glob('*.java')),*(production/(n+'.java') for n in ['SocialClient','SocialCredentials','SocialHttp','SyncSchedule'])]
        subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-cp',str(jar),'-d',temp,*map(str,sources)],check=True)
        def run(case):
            suite=CASE_SUITE[case]
            subprocess.run(['java','-cp',os.pathsep.join([temp,str(jar)]),'net.developer.chromavisuals.friends.'+suite,case],check=True,timeout=50)
        with ThreadPoolExecutor(max_workers=3) as pool:
            list(pool.map(run,[a.case] if a.case else CASE_SUITE))

if __name__=='__main__':
    main()
