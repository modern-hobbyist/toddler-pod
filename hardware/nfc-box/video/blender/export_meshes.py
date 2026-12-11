# Export the NFC box assembly (parts in assembled position) as STLs for the Blender animation pipeline.
import os
import sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'scripts'))
import parts as Pm
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'meshes') + '/'
def tm(m): return m if hasattr(m, 'export') else Pm.to_trimesh(m)
for n in ('shell', 'ring', 'base'):
    tm(Pm.load(n + '.stl')).export(OUT + n + '.stl')
c = Pm.load('card.stl'); c.apply_transform(Pm.card_seated_T(0.0)); tm(c).export(OUT + 'card.stl')
P = Pm.proxies()
for n in ('pn532_pcb', 'pn532_parts', 'switch', 'lever_seated', 'battery', 'feather'):
    tm(P[n]).export(OUT + n + '.stl')
print('ok')
