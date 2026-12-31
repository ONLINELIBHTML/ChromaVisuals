#!/usr/bin/env python3
"""Run real persisted row render paths with a recording font. No Minecraft/GPU needed.
python3 scripts/qa/literal-rows/run.py --gson /path/to/gson.jar [--baseline /path/to/Friends.19]
No network. Fixture config, sources and classes are created in a temporary directory.
"""
import argparse
import os
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory


def block(s, pos):
    opening = s.index('{', pos)
    depth = 1
    for t in re.finditer(r'[{}]', s[opening+1:]):
        depth += 1 if t[0] == '{' else -1
        if not depth:
            return s[pos:opening + 2 + t.start()]
    raise ValueError("Unterminated source block: " + s[pos:pos+80])


def method(s, name):
    m = re.search(r'(?m)^[ \t]*(?:(?:public|protected|private|static|final) +)+[\w.<>\[\],]+ +' + name + r'\(', s)
    if not m:
        raise ValueError("Missing production method " + name)
    return block(s, m.start()).strip()


def row(s, name, end):
    m = re.search(r'(?m)^\s*private [^\n]*class ' + name + r' extends ', s)
    val = block(s, m.start())
    return val[:val.index(end)].rstrip().removesuffix('@Override').rstrip() + '\n}'


def run(root, gson, old):
    src = root/'src/main/java/net/developer/chromavisuals'
    gui = src/'client/gui'
    compiled = ['Translations.java','config/SafeJsonFile.java','notepad/Notepad.java',
                'waypoint/Waypoint.java','waypoint/WaypointManager.java']
    cfg, way, pad, theme, mod = [p.read_text(encoding='utf-8') for p in
        [gui/'ConfigsScreen.java', gui/'WaypointListScreen.java',gui/'NotepadScreen.java',
         gui/'components/UiTheme.java',src/'client/ModFont.java']]
    padbase = block(pad,pad.index('private abstract static class Row'))
    # Sources of storage, dictionaries, and every row constructor and render body are production.
    # Exclude mouse/keyboard (unrelated here), menu shell, actual GPU and actual font atlas.
    fragments = {
        'PROFILE': method(cfg,'displayName') + method(cfg,'tr') + method(cfg,'summaryLine') + block(cfg,cfg.index('private final class PreviewCard')) + row(cfg,'ProfileRow','public boolean mouseClicked'),
        'WAYPOINT': method(way,'dimensionName') + row(way,'WaypointRow','public boolean mouseClicked'),
        'NOTEPAD': method(pad,'coords') + padbase[:padbase.index('        String buttonAt')]+'\n}' +
           ''.join(row(pad,n,'void press(') for n in ['NoteRow','TodoRow','PlaceRow','DeathRow']),
        'THEME': '\n'.join(method(theme,n) for n in ['tr','text','textLiteral','width','textCentered','fit','textFit','wrap'] +
          [n for n in ('fitLiteral','textFitLiteral','wrapLiteral') if re.search(r'\b(?:String|void|List<String>) '+n+r'\(',theme)]),
        'FONT': '\n'.join(method(mod,n) for n in ['width','widthLiteral','head','headLiteral','clipLiteral','draw','drawLiteral'])
                .replace('net.developer.chromavisuals.client.gui.components.UiTheme.', 'UiTheme.'),
    }
    template = (Path(__file__).parent/'Probe.java.in').read_text(encoding='utf-8')
    for k, v in fragments.items():
        template=template.replace('/*@'+k+'*/',v)
    fakes = {
        'net.developer.chromavisuals.ModConfig':'class ModConfig { public static boolean descriptionsRussian; }',
        'net.developer.chromavisuals.api.module.Module':'class Module { public String name(){return "Test module";} }',
        'net.developer.chromavisuals.api.module.ModuleManager':'class ModuleManager { public static java.util.List<Module> all(){return java.util.List.of(new Module());} }',
        'net.developer.chromavisuals.module.assist.AssistModule':'class AssistModule { public static final char ICON=1, ICON_END=2, ITEM=3; }',
        'net.fabricmc.loader.api.FabricLoader':'class FabricLoader { public static FabricLoader getInstance(){return new FabricLoader();} public java.nio.file.Path getConfigDir(){return java.nio.file.Path.of(System.getProperty("cv.configDir"));} }',
        'net.minecraft.client.Minecraft':'''class Minecraft { public static Minecraft getInstance(){return new Minecraft();}
            public Player player=new Player(); public static class Player { public int getBlockX(){return 1;} public int getBlockY(){return 2;} public int getBlockZ(){return 3;} }
            public World level=new World(); public static class World { public World dimension(){return this;} public String identifier(){return "minecraft:overworld";} }
            public Server getCurrentServer(){return null;} public Server getSingleplayerServer(){return null;}
            public static class Server { public String ip; public Server getWorldData(){return this;} public String getLevelName(){return "";} } }''',
    }
    with TemporaryDirectory(prefix='chroma-persisted-rows-') as d:
        tmp=Path(d); classes=tmp/'classes'; classes.mkdir()
        files=[src/f for f in compiled]; probe=tmp/'Probe.java'; probe.write_text(template,encoding='utf-8');files.append(probe)
        for fq,body in fakes.items():
            path=tmp/(fq.replace('.','/')+'.java');path.parent.mkdir(parents=True,exist_ok=True)
            path.write_text('package '+fq.rsplit('.',1)[0]+'; public '+body,encoding='utf-8');files.append(path)
        subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-encoding','UTF-8','-cp',str(gson),'-d',str(classes),*map(str,files)],check=True)
        cp=os.pathsep.join(map(str,[classes,gson,root/'src/main/resources']))
        base=['java','-ea','-Dcv.configDir='+str(tmp/'config'),'-cp',cp,'Probe']
        subprocess.run(base+['seed'],check=True)
        subprocess.run(base+['old' if old else 'fixed'],check=True)


if __name__=='__main__':
    ap=argparse.ArgumentParser(description=__doc__);ap.add_argument('--gson',type=Path,required=True);ap.add_argument('--root',type=Path,default=Path(__file__).resolve().parents[3]);ap.add_argument('--baseline',type=Path)
    args=ap.parse_args()
    if args.baseline:run(args.baseline.resolve(),args.gson.resolve(),True)
    run(args.root.resolve(),args.gson.resolve(),False)
