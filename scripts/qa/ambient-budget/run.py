#!/usr/bin/env python3
"""Compile exact ambient onTick classes, shared limiter and spawn path, using a recording world.
No Minecraft install or network. Dependencies: Python 3, JDK 17+. Counts are not hardware FPS.
Default uses the current source tree; --expect-baseline tests the unmodified Friends.21 source.
"""
import argparse
import hashlib
from pathlib import Path
import re
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
BASE_SHA = {
    'ParticlePackModules':'4cc0c4b7e65398c76de46972a51e6bb446951ac53a3fa027350d681e1c5350d8',
    'ParticlePack2Modules':'75a5da913ffb8ee041019a231b88c0a8f2e65e246eea6e3ea1b1c17e82ae8a1c',
    'OptimizationModule':'d6ec321103be11f0d6c539bd75cee9812c4e467141dd1ce3753c0f2846bea019',
    'PerformanceProfile':'54e3e6d6d1e42e5dad0738c47f345aad9d9be8c453070efc2be3ee3711eccaa7',
    'ModParticles':'907988c3e66d2530e93bde5106ff1b4ebc8a70fb096956fa958807604b6e87fb',
}

def block(text, start):
    opening = text.index('{', start)
    depth = 1
    for match in re.finditer('[{}]', text[opening+1:]):
        depth += 1 if match[0] == '{' else -1
        if depth == 0:
            return text[start:opening+match.start()+2]
    raise ValueError('Unterminated block')

def method(text, name):
    match = re.search(r'(?m)^[ \t]*(?:(?:private|static|public|final)\s+)*(?:\w+)\s+'+name+r'\(', text)
    if not match:
        raise ValueError(name)
    return block(text, match.start())

def run():
    args=argparse.ArgumentParser(description=__doc__)
    args.add_argument('--root', type=Path, default=HERE.parents[2])
    args.add_argument('--expect-baseline', action='store_true')
    args.add_argument('--write-reference', metavar='NEW_FILE', type=Path,
                      help='Only for independently reproducing the exact Friends.21 fingerprints; refuses overwrite.')
    o=args.parse_args()
    if o.write_reference and (not o.expect_baseline or o.write_reference.exists()):
        args.error('Creating a reference requires --expect-baseline and a new destination.')
    src=o.root/'src/main/java/net/developer/chromavisuals'
    files={n:(src/('client/render' if n=='ModParticles' else 'module/effects')/(n+'.java')).read_bytes() for n in BASE_SHA}
    if o.expect_baseline:
        for n,raw in files.items():
            if hashlib.sha256(raw).hexdigest()!=BASE_SHA[n]:
                raise ValueError('Not exact Friends.21 baseline: '+n)
    f={n:b.decode('utf8') for n,b in files.items()}
    def cls(file, name):
        return block(f[file], f[file].index('public static final class '+name+' '))
    def rand(file):
        return re.search(r'private static final Random RANDOM\s*=\s*new Random\(\);', f[file])[0]
    opt=f['OptimizationModule']
    prod = {
        'RAND1':rand('ParticlePackModules'), 'RAND2':rand('ParticlePack2Modules'),
        'RAINING':method(f['ParticlePackModules'],'raining'),
        'RAIN':cls('ParticlePackModules','RainRipplesModule').replace('net.minecraft.world.level.biome.Biome.', 'Biome.'),
        'POLLEN':cls('ParticlePackModules','PollenModule'), 'LAVA':cls('ParticlePack2Modules','LavaEmbersModule'),
        'PROFILE':block(f['PerformanceProfile'],f['PerformanceProfile'].index('enum PerformanceProfile')),
        'LIMITER':'\n'.join(method(opt,n) for n in ['profile','particleLimit','active','hasParticleRoom',
              'hasModParticleBudget','allowModParticle','clientTick']),
        'SPAWN':block(f['ModParticles'],f['ModParticles'].index('public final class ModParticles'))
                .replace('public final class ModParticles', 'static final class ModParticles')
                .replace('net.developer.chromavisuals.module.effects.OptimizationModule.', 'OptimizationModule.'),
    }
    # Passively count how often the hint is called. Neither the return value nor quota is altered.
    prod['LIMITER'], hits=re.subn(r'(boolean hasModParticleBudget\(\)\s*\{)',r'\1 hintCalls++;',prod['LIMITER'])
    assert hits==1
    code=(HERE/'Probe.java.in').read_text(encoding='utf8')
    for token, fragment in prod.items():
        marker='/*@'+token+'*/'
        assert code.count(marker)==1, marker
        code=code.replace(marker,fragment)
    with tempfile.TemporaryDirectory(prefix='chroma-ambient-probe-') as tmp:
        out=Path(tmp)/'Probe.java'
        out.write_text(code, encoding='utf8')
        subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-encoding','UTF-8','-d',tmp,str(out)],check=True)
        flags=['write',str(o.write_reference.resolve())] if o.write_reference else ['check',str(HERE/'friends21.tsv')]
        subprocess.run(['java','-ea','-cp',tmp,'Probe','baseline' if o.expect_baseline else 'candidate',*flags],check=True)
if __name__=='__main__':
    run()
