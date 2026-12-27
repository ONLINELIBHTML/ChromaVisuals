"""Check actual rendered status-footer warning colour, not a mockup."""
import re
from pathlib import Path
from PIL import Image
import os
out=Path(os.environ['CV_STATUS_QA'])
rects={n:tuple(map(int,r)) for n,*r in re.findall(r'CV_STATUS_RECT (\S+) (\d+) (\d+) (\d+) (\d+)',Path('social-status.log').read_text())}
counts={}
for name in ('store503','recovered','disconnect-en','disconnect-ru','retry-saved'):
    with Image.open(out/f'{name}.png') as img:
        x1,y1,x2,y2=rects[name]
        assert 0<=x1<x2<=img.width and 0<=y1<y2<=img.height,(name,img.size,rects[name])
        crop=img.convert('RGB').crop((x1,y1,x2,y2))
        counts[name]=sum(r>130 and g>80 and r>g+20 and g>b+25 for r,g,b in crop.getdata())
        crop.save(out/f'{name}-footer.png')
for normal in ('recovered','retry-saved'):
    assert counts[normal]<=5,(normal,'warning-colour footer remained',counts)
for warning in ('store503','disconnect-en','disconnect-ru'):
    assert counts[warning]>=8,(warning,'warning colour absent',counts)
print('CV_SOCIAL_STATUS_PIXELS_PASS',counts)
