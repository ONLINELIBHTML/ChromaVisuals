#!/usr/bin/env python3
"""Exercise production config stores, profile apply/undo, module classes and settings with an isolated disk.
Minecraft-only surfaces are small compile-time doubles. No game launch or user config access."""
from pathlib import Path
from tempfile import TemporaryDirectory
import argparse, json, os, subprocess

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--gson', required=True, type=Path)
    parser.add_argument('--root', type=Path, default=Path(__file__).resolve().parents[3])
    args=parser.parse_args()
    here=Path(__file__).resolve().parent
    main=args.root.resolve()/'src/main/java/net/developer/chromavisuals'
    files=['ModConfig.java','Translations.java','config/SafeJsonFile.java','config/ModuleConfigStore.java',
           'config/LegacyConfigIO.java','client/gui/LocalProfiles.java']
    files += ['api/module/'+x+'.java' for x in ['Category','Setting','BooleanSetting','NumberSetting',
              'ColorSetting','ModeSetting','KeybindSetting','ProfileChoiceSetting','TextSetting',
              'MenuLayout','Module','ModuleManager','ModuleGroup','FeatureGroups']]
    with TemporaryDirectory(prefix='cv-profile-persistence-') as temp:
        root=Path(temp); classes=root/'classes'; classes.mkdir()
        sources=[str(main/p) for p in files]+[str(here/'ProfilePersistenceChecks.java')]
        for fq,body in json.loads((here/'game-api-fakes.json').read_text(encoding='utf-8')).items():
            path=root/'stubs'/(fq.replace('.','/')+'.java')
            path.parent.mkdir(parents=True,exist_ok=True)
            path.write_text('package '+fq.rsplit('.',1)[0]+'; public '+body+'\n',encoding='utf-8')
            sources.append(str(path))
        gson=args.gson.resolve()
        subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-encoding','UTF-8','-cp',str(gson),'-d',str(classes),*sources],check=True)
        subprocess.run(['java','-ea','-Dcv.configDir='+str(root/'config'),'-cp',os.pathsep.join([str(classes),str(gson)]),
                        'net.developer.chromavisuals.client.gui.ProfilePersistenceChecks'],check=True,timeout=30)
if __name__=='__main__':
    main()
