#!/usr/bin/env python3
"""Run the actual ambient emitters, particle admission, pressure calculator and draw choices.
No Minecraft install/network/GPU required. Use --root to point at a full exact source tree;
--expect-baseline tests pre-optimization Friends.20. Workload counts are NOT real FPS.
"""
import argparse
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
NATURE_PATH = 'src/main/java/net/developer/chromavisuals'

def block(s, start):
    opening = s.index('{', start)
    depth = 1
    for m in re.finditer('[{}]', s[opening + 1:]):
        depth += 1 if m[0] == '{' else -1
        if depth == 0:
            return s[start:opening + m.start() + 2]
    raise ValueError('Unclosed production block')

def method(s, name):
    pattern = r'(?m)^[ \t]*(?:(?:private|static|public|protected|final)\s+)*(?:[\w.]+)\s+' + name + r'\('
    m = re.search(pattern, s)
    if not m: raise ValueError('Missing production method '+name)
    return block(s, m.start()).strip()

def main():
    arg = argparse.ArgumentParser(description=__doc__)
    arg.add_argument('--root', type=Path, default=HERE.parents[2])
    arg.add_argument('--expect-baseline', action='store_true')
    args = arg.parse_args()
    src = args.root.resolve()/NATURE_PATH
    effects = src/'module/effects'
    nature = (effects/'NatureAmbienceModules.java').read_text(encoding='utf8')
    opt = (effects/'OptimizationModule.java').read_text(encoding='utf8')
    mesh = (effects/'AmbientNatureMesh.java').read_text(encoding='utf8')
    particles = (src/'client/render/ModParticles.java').read_text(encoding='utf8')
    profile = (effects/'PerformanceProfile.java').read_text(encoding='utf8')
    methods = ['profile', 'particleLimit', 'active', 'allowModParticle']
    if not args.expect_baseline:
        methods += ['hasParticleRoom', 'hasModParticleBudget']
    replacements = {
        'PROFILE': block(profile, profile.index('enum PerformanceProfile')),
        'BUDGET': '\n'.join(method(opt, n) for n in methods),
        'PARTICLES': block(particles, particles.index('public final class ModParticles'))
            .replace('public final class ModParticles','static final class ModParticles')
            .replace('net.developer.chromavisuals.module.effects.OptimizationModule.', 'OptimizationModule.'),
        'LIFETIME': '\n'.join(method(mesh,n) for n in ['smooth','lifetime']),
        'FIREFLIES': block(nature,nature.index('public static final class FirefliesModule'))
            .replace('net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.', 'ClientPlayConnectionEvents.'),
        'LEAVES': block(nature,nature.index('public static final class FallingLeavesModule')),
        'HINT_TEST': '' if args.expect_baseline else (HERE/'hint-tests.java.in').read_text(encoding='utf8')
    }
    text = (HERE/'Probe.java.in').read_text(encoding='utf8')
    for k,v in replacements.items():
        token = '/*@'+k+'*/'
        if text.count(token)!=1: raise ValueError(token)
        text = text.replace(token,v)
    with TemporaryDirectory(prefix='chroma-nature-budget-') as tmp:
        p=Path(tmp)/'Probe.java'; p.write_text(text, encoding='utf8')
        subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-encoding','UTF-8','-d',tmp,str(p)],check=True)
        subprocess.run(['java','-ea','-cp',tmp,'Probe','baseline' if args.expect_baseline else 'candidate',
                        str(HERE/'leaf-sequences.tsv')],check=True)

if __name__=='__main__':
    main()
