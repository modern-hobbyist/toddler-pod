# NFC card box V2: independent reference geometry (manifold3d) for the SolidCraft build.
# Use frame: z up, z=0 = table side of the shell, origin on the slot centre (box centre in XY).
# Card frame (card body on its own): x across (+-cw/2), y up from card bottom, z = thickness (back face z=0).
# Purpose: expected volumes/bboxes for each SolidCraft stage, clash checks against component proxies,
# and meshes for renders. Kif, V1 2026-12-02, V2 (rounded rectangle, flush USB-C) 2026-12-04.
import math, numpy as np
from manifold3d import Manifold, CrossSection

SEG = 256
P = dict(
    W=101.7, D=75.0, Rc=14.0,            # outer footprint (rounded rectangle) and corner radius
    H=47.3, skin=2.4, wall=3.0, bw=1.8,  # height, top skin, side wall, wall beside the base (rebate)
    tb=4.0, cb=0.3, gapb=0.2,            # base thickness, base-to-rebate clearance, gap under hanging walls
    sw=3.8, shl=28.7, rw=1.2, fw=1.6, ew=1.6, mouth=2.0, topch=2.5, botch=0.8, bch=0.5,
    db=40.0,                             # card seat depth below the top face
    cw=56.0, ch=64.0, ct=3.0, cch=3.0, ctr=8.0, cedge=0.6,
    tag_y=16.9, tag_d=26.0, tag_z0=0.8, tag_z1=1.4,
    art_x=25.3, art_y0=3.7, art_y1=60.3, art_r=4.0, art_dep=0.4,
    # USB-C (receptacle measured on Adafruit's Feather V2 model, placed by FEATHER_T)
    usb_y=-16.016, usb_z=38.725, usb_w=8.94, usb_h=3.26, usb_r=1.26, usb_c=0.30, usb_bev=0.6,   # r: outline corner radius of Adafruit's model (from its section area)
    usb_skin_in=49.70,                   # inner face of the thin skin in front of the board end
    screw_x=44.5, screw_y=11.0,          # two lock screws, diagonal: (+x,+y) and (-x,-y)
    foot_x=36.0, foot_y=23.0,
)
P['W2'] = P['W'] / 2; P['D2'] = P['D'] / 2
P['zs'] = P['H'] - P['skin']          # skin underside 44.9
P['zw'] = P['tb'] + P['gapb']         # bottom of hanging internal walls 4.2
P['zseat'] = P['H'] - P['db']         # card bottom when seated 7.3

def box(x0, x1, y0, y1, z0, z1):
    return Manifold.cube([x1 - x0, y1 - y0, z1 - z0]).translate([x0, y0, z0])

def cyl(x, y, z0, z1, d, seg=SEG):
    return Manifold.cylinder(z1 - z0, d / 2, d / 2, seg).translate([x, y, z0])

def cyl_y(x, z, y0, y1, d, seg=64):
    return Manifold.cylinder(y1 - y0, d / 2, d / 2, seg).rotate([-90, 0, 0]).translate([x, y0, z])

def rrect(hx, hy, r):
    return CrossSection.square([2 * (hx - r), 2 * (hy - r)], True).offset(r, circular_segments=SEG)

def rrect_slab(hx, hy, r, z0, z1):
    return Manifold.extrude(rrect(hx, hy, r), z1 - z0).translate([0, 0, z0])

def stadium(length, width, z0, z1):
    # obround centred on origin along X, overall length, width
    r = width / 2; a = length / 2 - r
    cs = CrossSection.circle(r, 128).translate([-a, 0]) + CrossSection.circle(r, 128).translate([a, 0]) + CrossSection.square([2 * a, width]).translate([-a, -r])
    return Manifold.extrude(cs, z1 - z0).translate([0, 0, z0])

def stadium_x(x0, x1, y, z, wy, hz):
    # stadium (long axis Y, overall wy, height hz) extruded along +X from x0 to x1
    r = hz / 2; a = wy / 2 - r
    cs = CrossSection.circle(r, 128).translate([-a, 0]) + CrossSection.circle(r, 128).translate([a, 0]) + CrossSection.square([2 * a, hz]).translate([-a, -r])
    # cs in (u, v) -> world (y + u, z + v); extrude along +X
    m = Manifold.extrude(cs, x1 - x0)                       # (u, v, e)
    m = m.transform(np.array([[0, 0, 1, x0], [1, 0, 0, y], [0, 1, 0, z]], dtype=float))
    return m

def rr_x(x0, x1, y, z, wy, hz, r):
    # rounded rectangle (wy along Y, hz along Z, corner radius r) extruded along +X from x0 to x1
    m = Manifold.extrude(rrect(wy / 2, hz / 2, r), x1 - x0)
    return m.transform(np.array([[0, 0, 1, x0], [1, 0, 0, y], [0, 1, 0, z]], dtype=float))

def xz_prism(pts, y0, y1):
    # polygon in (x, z), extruded along +Y from y0 to y1
    cs = CrossSection([pts])                                # (x, z)
    m = Manifold.extrude(cs, y1 - y0)                       # (x, z, e)
    return m.transform(np.array([[1, 0, 0, 0], [0, 0, 1, y0], [0, 1, 0, 0]], dtype=float))

FEATHER_X0, FEATHER_Y0 = 49.5, -4.6     # board frame -> box: x = X0 - xf, y = Y0 - yf (component side up)
# V2: pins only at the far end (xf 48.26); the USB end sits in the wall pocket with the receptacle in the opening
FEATHER_HOLES = [(FEATHER_X0 - 48.26, FEATHER_Y0 - yf) for yf in (2.54, 20.32)]

# ---------------- Shell ----------------
def outer_body():
    p = P; W2, D2, R, H = p['W2'], p['D2'], p['Rc'], p['H']
    a, c = p['botch'], p['topch']
    return Manifold.batch_hull([rrect_slab(W2 - a, D2 - a, R - a, 0, 0.001), rrect_slab(W2, D2, R, a, H - c),
                                rrect_slab(W2 - c, D2 - c, R - c, H - 0.001, H)])

def usb_cutters():
    p = P; W2, wall = p['W2'], p['wall']
    xi = W2 - wall; xs = p['usb_skin_in']
    x0 = 46.5                                   # starts inside the cavity so it also clears the board corner at the rounded inner corner
    pocket = xz_prism([(x0, 35.33 - (xs - x0)), (xs, 35.33), (xs, 41.0), (x0, 41.0)], -27.76, -4.3)
    uy, uz = p['usb_y'], p['usb_z']; c = p['usb_c']; ow, oh, orr = p['usb_w'] + 2 * c, p['usb_h'] + 2 * c, p['usb_r'] + c; b = p['usb_bev']
    # opening = the receptacle outline offset by the clearance (corner radius = receptacle's + clearance), 45 deg bevel outside
    opening = rr_x(xi - 1, W2 + 1, uy, uz, ow, oh, orr)
    bevel = Manifold.hull(rr_x(W2 - b, W2 - b + 0.001, uy, uz, ow, oh, orr) + rr_x(W2 + 0.5, W2 + 0.501, uy, uz, ow + 2 * b + 1.0, oh + 2 * b + 1.0, orr + b + 0.5))
    return pocket, opening, bevel

def shell_parts():
    p = P; H = p['H']; zw, zs = p['zw'], p['zs']
    W2, D2, R, wall, bw = p['W2'], p['D2'], p['Rc'], p['wall'], p['bw']
    s = outer_body()
    st = {'A_blank': s}
    s = s - rrect_slab(W2 - wall, D2 - wall, R - wall, p['tb'] - 0.001, zs)     # cavity
    s = s - rrect_slab(W2 - bw, D2 - bw, R - bw, -1, p['tb'])                  # base rebate (ledge at z = tb)
    st['B_hollow'] = s
    hs, hw = p['shl'], p['sw'] / 2
    # internal walls (as V1)
    s = s + box(-hs - p['ew'], hs + p['ew'], -hw - p['fw'], -hw, zw, zs)     # front wall
    s = s + box(-hs - p['ew'], hs + p['ew'], hw, hw + p['rw'], zw, zs)       # reader (back) wall
    s = s + box(-hs - p['ew'], -hs, -hw - p['fw'], hw + p['rw'], zw, zs)     # -X end wall
    s = s + box(28.7, 41.3, -4.8, 4.8, zw, zs)                                 # switch housing (to 41.3 since 2026-12-12: 10.5 mm switch body)
    s = s + box(20.85, 23.6, 3.1, 6.5, zw, zs) + box(-23.6, -20.85, 3.1, 6.5, zw, zs)   # PN532 rails
    # battery pocket, 2026-12-12: Charlie's LiPo measured 54 x 34.34 x 10.38 -> pocket 55.0 x 11.4 (0.5 per side), centred y 24
    s = s + box(-29.1, 29.1, 16.7, 18.3, zw, zs) + box(-29.1, 29.1, 29.7, 31.3, zw, zs) # battery long walls
    s = s + box(-29.1, -27.5, 16.7, 31.3, zw, 20.0) + box(27.5, 29.1, 16.7, 31.3, zw, 20.0)  # battery end walls (low)
    for sg in (1, -1):                                                         # lock-screw bosses, flush with the ledge
        s = s + cyl(sg * p['screw_x'], sg * p['screw_y'], p['tb'], zs, 8.0)
    for (x, y) in FEATHER_HOLES:
        s = s + cyl(x, y, 37.1, zs, 4.5, 64) + cyl(x, y, 34.4, 37.1, 2.3, 64)
        s = s + Manifold.cylinder(0.4, 0.75, 1.15, 64).translate([x, y, 34.0])   # 0.4 mm tip chamfer: lead-in for the swing-up
    s = s + box(-2.95, -1.45, -21.5, -10.5, 34.5, zs)                          # Feather end stop (takes plug push)
    s = s - box(28.6, 41.4, -4.9, -4.3, 31.0, zs)                              # relief in the switch housing for the Feather edge (V1 overlapped 0.2)
    s = s + cyl(18.26, -10.7, 40.2, zs, 6.4, 64)                               # light tube
    st['C_internals'] = s
    # slot through, mouth chamfer
    s = s - box(-hs, hs, -hw, hw, -1, H + 1)
    m = p['mouth']
    mouth = Manifold.hull(box(-hs - m, hs + m, -hw - m, hw + m, H, H + 0.01) + box(-hs, hs, -hw, hw, H - m, H - m + 0.01))
    s = s - mouth - box(-hs - m - 0.01, hs + m + 0.01, -hw - m - 0.01, hw + m + 0.01, H, H + 1)
    st['D_slot'] = s
    # seat slopes (card V seat) both ends
    for sgn in (1, -1):
        pts = [(28.7, 11.0), (24.0, 6.3), (24.0, zw), (28.7, zw)]
        cs = CrossSection([[(sgn * x, z) for x, z in pts]] if sgn > 0 else [[(sgn * x, z) for x, z in reversed(pts)]])
        blk = Manifold.extrude(cs, p['sw']).rotate([90, 0, 0]).translate([0, hw, 0])
        s = s + blk
    st['E_slopes'] = s
    # switch pocket, lever window, terminal slit, ribs, filament pin (as V1)
    # switch pocket, 2026-12-12 (rev. b): measured BODY 10.5 x 6.44 x 20 (plunger boss on top of that). Body top stays on the 29.2
    # shoulder, so the lever geometry is unchanged; the extra height goes to the terminal side. The pin hole is a slot x 35.8..36.8
    # so the pin fits whether the hole sits 6.6 mm (datasheet) or up to 7.6 mm below the body top
    s = s - box(28.0, 29.2, -2.6, 2.6, 3.0, 30.9)
    s = s - box(29.2, 39.9, -3.35, 3.35, 3.0, 30.9)
    s = s - box(38.8, 42.0, -1.8, 1.8, 3.0, 30.4)
    s = s + box(39.6, 39.9, 2.2, 2.8, 10.6, 30.5) + box(39.6, 39.9, -2.8, -2.2, 10.6, 30.5)
    s = s - cyl_y(35.8, 15.8, -6, 6, 2.0) - cyl_y(36.8, 15.8, -6, 6, 2.0) - box(35.8, 36.8, -6, 6, 14.8, 16.8)
    # PN532 grooves
    s = s - box(20.6, 21.6, 3.1, 4.9, 3.0, zs) - box(-21.6, -20.6, 3.1, 4.9, 3.0, zs)
    # screw pilots, light tube bore
    for sg in (1, -1):
        s = s - cyl(sg * p['screw_x'], sg * p['screw_y'], 3.0, 14.2, 2.5, 64)
    s = s - cyl(18.26, -10.7, 39.0, zs, 4.6, 64)
    st['F_cuts'] = s
    pocket, opening, bevel = usb_cutters()
    s = s - pocket - opening - bevel
    st['G_usb'] = s
    # ring pocket in the skin
    ring = stadium(85.4, 25.4, zs, H) - stadium(77.4, 17.4, zs - 0.1, H + 0.1)
    s = s - ring
    st['H_ring'] = s
    return s, ring, st

def base_part():
    p = P; W2, D2, R, bw, cb = p['W2'], p['D2'], p['Rc'], p['bw'], p['cb']
    hx, hy, r = W2 - bw - cb, D2 - bw - cb, R - bw - cb; c = p['bch']
    b = Manifold.batch_hull([rrect_slab(hx - c, hy - c, r - c, 0, 0.001), rrect_slab(hx, hy, r, c, p['tb'])])
    st = {'A_plate': b}
    b = b - stadium(54.0, 5.2, -1, 5).translate([2.5, 0, 0])            # crumb drain x -24.5..29.5
    for sg in (1, -1):
        x, y = sg * p['screw_x'], sg * p['screw_y']
        b = b - cyl(x, y, -1, 5, 3.4, 64) - cyl(x, y, -1, 2.2, 6.5, 64)   # M3 clearance + counterbore
    for sx in (1, -1):
        for sy in (1, -1):
            b = b - cyl(sx * p['foot_x'], sy * p['foot_y'], -1, 1.0, 13.5, 128)
    st['B_cuts'] = b
    return b, st

def card_part():
    p = P; hw = p['cw'] / 2; c = p['cch']
    pts = [(-hw + c, 0), (hw - c, 0), (hw, c), (hw, p['ch']), (-hw, p['ch']), (-hw, c)]
    cs = CrossSection([pts])
    r = p['ctr']
    corner = lambda sx: (CrossSection.square([r, r]).translate([sx * hw - (r if sx > 0 else 0), p['ch'] - r]) - CrossSection.circle(r, 128).translate([sx * (hw - r), p['ch'] - r]))
    cs = cs - corner(1) - corner(-1)
    k = Manifold.extrude(cs, p['ct'])
    return k, cs

if __name__ == '__main__':
    t = xz_prism([(0, 0), (2, 0), (2, 1), (0, 1)], 5, 6)
    print('xz_prism test bounds (expect 0,5,0 .. 2,6,1):', [round(v, 3) for v in t.bounding_box()], round(t.volume(), 3))
    t = stadium_x(0, 1, 10, 20, 8, 3)
    print('stadium_x test bounds (expect 0,6,18.5 .. 1,14,21.5):', [round(v, 3) for v in t.bounding_box()])
    s, ring, st = shell_parts()
    for k, v in st.items():
        b = v.bounding_box(); print('shell', k, round(v.volume(), 1), [round(x, 2) for x in b])
    print('ring', round(ring.volume(), 1), [round(x, 2) for x in ring.bounding_box()])
    b, sb = base_part()
    for k, v in sb.items():
        print('base', k, round(v.volume(), 1), [round(x, 2) for x in v.bounding_box()])
