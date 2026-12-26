"""Run two real SocialClient JVMs using fresh game directories and a localhost relay.
Only two types are fakes: FabricLoader.getGameDir and the Minecraft player/world/server locator.
Example: python3 qa/social-jvm/test.py . /path/to/gson.jar
Requires Java >= 21 (jdk.compiler), Python >= 3.10 and the project's normal Gson dependency.
No public Minecraft/relay login, production accounts, or Java dependencies downloaded.
"""
from __future__ import annotations
from contextlib import suppress
from pathlib import Path
from tempfile import TemporaryDirectory
import os,socket,subprocess,sys,time,urllib.request

def main(project,jar):
    project=Path(project).resolve(); jar=Path(jar).resolve()
    if not jar.is_file(): raise ValueError("Pass the build's Gson JAR as argument 2")
    here=Path(__file__).resolve().parent
    with TemporaryDirectory(prefix="chroma-java-peers-") as directory:
        run=Path(directory)
        for name in ("classes","sync","gameA","gameB"): (run/name).mkdir()
        prod=project/"src/main/java/net/developer/chromavisuals/friends"
        sources=[str(prod/f"{name}.java") for name in ("SocialClient","SocialHttp","SocialCredentials")]
        subprocess.run(["java","-m","jdk.compiler/com.sun.tools.javac.Main","-cp",str(jar),"-d",str(run/"classes"),*sources,*map(str,sorted((here/"src").glob("*.java")))],check=True)
        with socket.socket() as probe:
            probe.bind(("127.0.0.1",0));port=probe.getsockname()[1]
        origin=f"http://127.0.0.1:{port}"
        service=subprocess.Popen([sys.executable,"-B",str(project/"social-service/server.py"),"--host","127.0.0.1","--port",str(port),"--db",str(run/"test.sqlite"),"--ttl","75"],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        peers={}
        try:
            for _ in range(75):
                try:
                    with urllib.request.urlopen(origin+"/healthz",timeout=.4) as resp:
                        if resp.status==200: break
                except OSError: time.sleep(.08)
            else: raise AssertionError("local relay did not start")
            for who in ("A","B"):
                peers[who]=subprocess.Popen(["java",f"-Dcv.gameDir={run / ('game'+who)}","-cp",os.pathsep.join((str(run/"classes"),str(jar))),"net.developer.chromavisuals.friends.SocialJvmProbe",who,str(run/"sync"),origin], stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True)
            deadline=time.monotonic()+210
            outputs={k:p.communicate(timeout=max(.1,deadline-time.monotonic()))[0] for k,p in peers.items()}
            for k,p in peers.items():
                print(outputs[k],end="")
                if p.returncode!=0 or "SOCIAL_DUAL_JVM_PASS_"+k not in outputs[k]:raise AssertionError("client "+k+" failed")
            print("SOCIAL_DUAL_JVM_OK")
        finally:
            for p in [*peers.values(),service]:
                if p.poll() is None:
                    p.terminate()
                    with suppress(subprocess.TimeoutExpired):p.wait(timeout=3)
                    if p.poll() is None:p.kill();p.wait()
if __name__=="__main__":
    main(*sys.argv[1:])
