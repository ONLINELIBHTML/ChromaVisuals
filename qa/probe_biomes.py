from pathlib import Path
from zipfile import ZipFile, BadZipFile
root=Path.home()/'.gradle'/'caches'/'fabric-loom'
for jar in root.rglob('*.jar'):
    try:
        with ZipFile(jar) as z:
            data=z.read('data/minecraft/worldgen/biome/plains.json')
    except (BadZipFile,KeyError): continue
    print('using built-in vanilla data codec fixture from',jar.name);break
else: raise SystemExit('No vanilla registry fixture in Loom cache')
for ns,path in [('qa_west','hidden_grove'),('qa_east','hidden_grove'),('qa_west','caverns/silver_pine'),('qa_west','clear')]:
    f=Path('src/gametest/resources/data')/ns/'worldgen'/'biome'/(path+'.json')
    f.parent.mkdir(parents=True,exist_ok=True);f.write_bytes(data)
