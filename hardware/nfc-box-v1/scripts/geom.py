# NFC card box: independent reference geometry (manifold3d) for the SolidCraft build.
# Use frame: z up, z=0 = table side of the shell rim, origin on the puck axis.
# Card frame (card body on its own): x across (+-cw/2), y up from card bottom, z = thickness (back face z=0).
# Purpose: expected volumes/bboxes for each SolidCraft stage, clash checks against component proxies,
# and meshes for renders. Kif, 2026-12-02.
import math, numpy as np
from manifold3d import Manifold, CrossSection

SEG = 256
P = dict(
    R=60.0, H=47.3, skin=2.4, wall=3.0,
    tb=4.0, Rb=54.0, cb=0.3, lug=2.0, lc=0.25, twist=30.0,
    sw=3.8, shl=28.7, rw=1.2, fw=1.6, ew=1.6, gapb=0.2, mouth=2.0, topch=2.5, botch=1.0,
    db=40.0,                       # card seat depth below the top face
    cw=56.0, ch=64.0, ct=3.0, cch=3.0, ctr=8.0, cedge=0.6,
    tag_y=16.9, tag_d=26.0, tag_z0=0.8, tag_z1=1.4,
    art_x=25.3, art_y0=3.7, art_y1=60.3, art_r=4.0, art_dep=0.4,
)
P['Rin'] = P['R'] - P['wall']
P['Rband'] = P['Rb'] + P['cb']
P['zs'] = P['H'] - P['skin']          # skin underside 44.9
P['zw'] = P['tb'] + P['gapb']         # bottom of hanging internal walls 4.2
P['zseat'] = P['H'] - P['db']         # card bottom when seated 7.3

def box(x0, x1, y0, y1, z0, z1):
    return Manifold.cube([x1 - x0, y1 - y0, z1 - z0]).translate([x0, y0, z0])

def cyl(x, y, z0, z1, d, seg=SEG):
    return Manifold.cylinder(z1 - z0, d / 2, d / 2, seg).translate([x, y, z0])

def cyl_y(x, z, y0, y1, d, seg=64):
    # cylinder along +Y
    return Manifold.cylinder(y1 - y0, d / 2, d / 2, seg).rotate([-90, 0, 0]).translate([x, y0, z])

def revolve(pts, deg=360.0, start=0.0):
    m = Manifold.revolve(CrossSection([pts]), SEG, deg)
    return m.rotate([0, 0, start]) if start else m

def stadium(length, width, z0, z1):
    # obround centred on origin along X, overall length, width
    r = width / 2; a = length / 2 - r
    cs = CrossSection.circle(r, 128).translate([-a, 0]) + CrossSection.circle(r, 128).translate([a, 0]) + CrossSection.square([2 * a, width]).translate([-a, -r])
    return Manifold.extrude(cs, z1 - z0).translate([0, 0, z0])

# ---------------- Shell ----------------
def shell_parts():
    p = P; R, H = p['R'], p['H']
    outer = revolve([(0, 0), (R - p['botch'], 0), (R, p['botch']), (R, H - p['topch']), (R - p['topch'], H), (0, H)])
    cav = revolve([(0, -1), (p['Rband'], -1), (p['Rband'], p['tb']), (p['Rin'], p['tb'] + p['Rin'] - p['Rband']), (p['Rin'], p['zs']), (0, p['zs'])])
    s = outer - cav
    st = {}; st['A_body'] = s
    zw, zs = p['zw'], p['zs']
    hs, hw = p['shl'], p['sw'] / 2
    # internal walls
    s = s + box(-hs - p['ew'], hs + p['ew'], -hw - p['fw'], -hw, zw, zs)     # front wall
    s = s + box(-hs - p['ew'], hs + p['ew'], hw, hw + p['rw'], zw, zs)       # reader (back) wall
    s = s + box(-hs - p['ew'], -hs, -hw - p['fw'], hw + p['rw'], zw, zs)     # -X end wall
    s = s + box(28.7, 40.3, -4.8, 4.8, zw, zs)                                 # switch housing
    s = s + box(20.85, 23.6, 3.1, 6.5, zw, zs) + box(-23.6, -20.85, 3.1, 6.5, zw, zs)   # PN532 rails
    s = s + box(-32.1, 32.1, 18.4, 20.0, zw, zs) + box(-32.1, 32.1, 28.0, 29.6, zw, zs) # battery long walls
    s = s + box(-32.1, -30.5, 18.4, 29.6, zw, 20.0) + box(30.5, 32.1, 18.4, 29.6, zw, 20.0)  # battery end walls (low)
    s = s + cyl(-40, 25, zw, zs, 8.0)                                          # screw boss
    for (x, y) in FEATHER_HOLES:
        s = s + cyl(x, y, 37.1, zs, 4.5, 64) + cyl(x, y, 34.0, 37.1, 2.3, 64)
    s = s + cyl(18.26, -10.7, 40.2, zs, 6.4, 64)                               # light tube
    st['B_internals'] = s
    # slot through, mouth chamfer
    s = s - box(-hs, hs, -hw, hw, -1, H + 1)
    m = p['mouth']
    mouth = Manifold.hull(box(-hs - m, hs + m, -hw - m, hw + m, H, H + 0.01) + box(-hs, hs, -hw, hw, H - m, H - m + 0.01))
    s = s - mouth.translate([0, 0, 0.0]) - box(-hs - m - 0.01, hs + m + 0.01, -hw - m - 0.01, hw + m + 0.01, H, H + 1)
    st['C_slot'] = s
    # seat slopes (card V seat) both ends
    for sgn in (1, -1):
        pts = [(28.7, 11.0), (24.0, 6.3), (24.0, zw), (28.7, zw)]
        cs = CrossSection([[(sgn * x, z) for x, z in pts]] if sgn > 0 else [[(sgn * x, z) for x, z in reversed(pts)]])
        blk = Manifold.extrude(cs, p['sw']).rotate([90, 0, 0]).translate([0, hw, 0])
        s = s + blk
    st['D_slopes'] = s
    # switch pocket, lever window, terminal slit, ribs, filament pin
    s = s - box(28.0, 29.2, -2.6, 2.6, 3.0, 30.5)
    s = s - box(29.2, 38.9, -3.35, 3.35, 3.0, 30.5)
    s = s - box(38.8, 41.0, -1.8, 1.8, 3.0, 30.0)
    s = s + box(38.65, 38.9, 2.2, 2.8, 10.6, 30.5) + box(38.65, 38.9, -2.8, -2.2, 10.6, 30.5)
    s = s - cyl_y(35.8, 15.8, -6, 6, 2.0)
    # PN532 grooves
    s = s - box(20.6, 21.6, 3.1, 4.9, 3.0, zs) - box(-21.6, -20.6, 3.1, 4.9, 3.0, zs)
    # screw pilot, light tube bore
    s = s - cyl(-40, 25, 3.0, 14.2, 2.5, 64)
    s = s - cyl(18.26, -10.7, 39.0, zs, 4.6, 64)
    st['E_cuts'] = s
    # USB tunnel along +X
    tun = stadium(14.0, 8.5, 0, 12).rotate([0, 90, 0])  # stadium in XY extruded along z -> rotate so extrusion is +X
    # after rotate([0,90,0]): (x,y,z)->(z,y,-x): stadium long axis (x) -> -z. we want long axis along Y: rotate first about z
    tun = stadium(16.0, 9.0, 0, 12).rotate([0, 0, 90]).rotate([0, 90, 0]).translate([50.0, -16.03, 38.23])
    s = s - tun
    st['F_usb'] = s
    # bayonet: grooves and entry notches, 3x
    for k in range(3):
        lockc = 90 + 120 * k
        g = revolve([(53.8, 4.25), (53.8, 1.446), (56.604, 4.25)], 52.0, lockc - 41.0)
        n = revolve([(53.8, -0.5), (56.7, -0.5), (56.7, 4.25), (53.8, 4.25)], 22.0, lockc - 30.0 - 11.0)
        s = s - g - n
    st['G_bayonet'] = s
    # ring pocket in the skin
    ring = stadium(85.4, 25.4, zs, H) - stadium(77.4, 17.4, zs - 0.1, H + 0.1)
    s = s - ring
    st['H_ring'] = s
    return s, ring, st

def base_part():
    p = P
    b = cyl(0, 0, 0, p['tb'], 2 * p['Rb'])
    st = {'A_disc': b}
    for k in range(3):
        lockc = 90 + 120 * k
        b = b + revolve([(53.5, 4.0), (53.5, 1.5), (56.0, 4.0)], 20.0, lockc - 10.0)
    st['B_lugs'] = b
    b = b - stadium(54.0, 5.2, -1, 5).translate([2.5, 0, 0])            # drain x -24.5..29.5
    b = b - cyl(-40, 25, -1, 5, 3.4, 64) - cyl(-40, 25, -1, 2.2, 6.5, 64)  # screw clearance + counterbore
    for a in (45, 135, 225, 315):
        b = b - cyl(46 * math.cos(math.radians(a)), 46 * math.sin(math.radians(a)), -1, 1.0, 13.5, 128)
    st['C_cuts'] = b
    return b, st

def card_part():
    p = P; hw = p['cw'] / 2; c = p['cch']
    pts = [(-hw + c, 0), (hw - c, 0), (hw, c), (hw, p['ch']), (-hw, p['ch']), (-hw, c)]
    cs = CrossSection([pts])
    # round top corners R ctr (in plane)
    r = p['ctr']
    corner = lambda sx: (CrossSection.square([r, r]).translate([sx * hw - (r if sx > 0 else 0), p['ch'] - r]) - CrossSection.circle(r, 128).translate([sx * (hw - r), p['ch'] - r]))
    cs = cs - corner(1) - corner(-1)
    k = Manifold.extrude(cs, p['ct'])
    # perimeter chamfer cedge on both faces: intersect with hull of offset outlines
    e = p['cedge']
    inner = cs.offset(-e, CrossSection.JoinType.Round if hasattr(CrossSection, 'JoinType') else 2)
    return k, cs

FEATHER_X0, FEATHER_Y0 = 49.5, -4.6     # board frame -> box: x = X0 - xf, y = Y0 - yf (component side up)
FEATHER_HOLES = [(FEATHER_X0 - xf, FEATHER_Y0 - yf) for xf in (2.54, 48.26) for yf in (2.54, 20.32)]

if __name__ == '__main__':
    s, ring, st = shell_parts()
    for k, v in st.items():
        b = v.bounding_box(); print('shell', k, round(v.volume(), 1), [round(x, 2) for x in b])
    print('ring', round(ring.volume(), 1), [round(x, 2) for x in ring.bounding_box()])
    b, sb = base_part()
    for k, v in sb.items():
        print('base', k, round(v.volume(), 1), [round(x, 2) for x in v.bounding_box()])
