#!/usr/bin/env python3
"""Compile and run actual SocialClient twice against fresh local relay. Only Minecraft pointer and Fabric directory stubbed."""
from pathlib import Path
from tempfile import TemporaryDirectory
import argparse,time,os,subprocess
from replay import worker,python_relay

def run(args):
    with TemporaryDirectory(prefix="nick-production-jvm-") as td:
        run=Path(td);classes=run/"classes";classes.mkdir();game=run/"game";game.mkdir()
        here=Path(__file__).resolve().parent
        prod=args.source.resolve()/"src/main/java/net/developer/chromavisuals/friends"
        jar=args.gson.resolve()
        subprocess.run(["java","-m","jdk.compiler/com.sun.tools.javac.Main","-cp",str(jar),"-d",str(classes),*map(str,sorted((here/"jvm").glob("*.java"))),*map(str,[prod/(n+".java") for n in ("SocialClient","SocialHttp","SocialCredentials","SyncSchedule")])],check=True)
        cp=os.pathsep.join((str(classes),str(jar)))
        if args.wrangler:
            fixture=worker(args.relay.resolve(),run/"persist",ttl=75,wrangler=args.wrangler.resolve())
        else:
            fixture=python_relay(args.relay.resolve(),run/"db.sqlite",ttl=75)
        with fixture as relay:
            for suffix,expect in (([],"NICK_JVM_PASS duplicate refused"),(["restart"],"NICK_JVM_PASS_RESTART")):
                p=subprocess.run(["java","-Dcv.gameDir="+str(game),"-cp",cp,"net.developer.chromavisuals.friends.NicknameJvmProbe",relay.root,str(run/"expect.txt"),*suffix],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,timeout=185)
                print(p.stdout,end="",flush=True)
                assert p.returncode==0 and expect in p.stdout,"JVM probe failed"
if __name__=="__main__":
    q=argparse.ArgumentParser()
    q.add_argument("source",type=Path);q.add_argument("relay",type=Path);q.add_argument("--gson",required=True,type=Path);q.add_argument("--wrangler",type=Path)
    run(q.parse_args())
