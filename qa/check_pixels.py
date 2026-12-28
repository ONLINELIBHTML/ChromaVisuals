from PIL import Image
from pathlib import Path
files=sorted(Path('proof').glob('*.png'))
assert {p.stem for p in files}=={t+'-'+r for t in ('01-en-large','02-ru-small') for r in ('J','social')}
for path in files:
 im=Image.open(path).convert('RGB')
 assert im.size==((640,480) if 'small' in path.stem else (1280,720))
 assert len(set(im.resize((160,120)).getdata()))>70
 print('CV_SHORTCUT_FRAME',path.stem,im.size)
