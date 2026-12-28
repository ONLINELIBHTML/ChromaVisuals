from PIL import Image
from pathlib import Path
p=Path('proof'); files=sorted(p.glob('*.png')); assert files
required={f'{tag}-{route}' for tag,routes in [('01-en-large',['title','reader']),('02-ru-small',['title','reader']),('03-ru-small',['J','world-reader']),('04-en-large',['J','world-reader'])] for route in routes}; assert required<={f.stem for f in files},required-{f.stem for f in files}
for f in files:
    im=Image.open(f).convert('RGB'); exp=(640,480) if 'small' in f.stem else (960,400) if 'mid' in f.stem else (1280,720); assert im.size==exp,(f,im.size,exp)
    assert len(set(im.resize((160,120)).getdata()))>70,f
    print('CV_JOURNAL_FRAME',f.stem,im.size)
print('CV_JOURNAL_FRAMES_PASS',len(files))
