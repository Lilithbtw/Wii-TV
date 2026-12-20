"""Renders the Tomodachi Life bodies and outfits (optional sources, see sources.json) to sprites for the plaza.

Each outfit is a skinned model in a T-pose. It is posed here (arms down, a walk cycle, dangling when carried,
waving) and drawn from the same four views as the heads, in head units with the feet at y = 0 and the shoulders
where the channel's own body has them, so heads sit on it unchanged.

Every frame is three sprites, coloured on the TV:
  _c  the outfit's own colours, lit;
  _t  where it takes the Mii's favourite colour: light in red (divided by shadeMax), amount in alpha;
  _s  where it shows skin (hands, neck): the same, tinted with the skin colour.

Output: OUT/lo/body/<outfit>/<frame>_<view>_<layer>.png (and hi/ for the maker's front view), and
OUT/metabody.json with the sprites' origins and the outfit list.

python3 bodies.py --preview <outfit-folder> <out.png>  renders one model's frames to a contact sheet.
"""
import glob
import json
import multiprocessing
import os
import re
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import paths  # noqa: E402
from dae import Model  # noqa: E402
from r3d import Cam, Frame, raster, unit_normals  # noqa: E402

SRC = paths.SRC + 'tomodachi/'
OUT = paths.OUT

SHADE_MAX = 1.25
LIGHT = np.array([0.25, 0.45, 0.86]) / np.linalg.norm([0.25, 0.45, 0.86])
SHOULDER_Y = 1.16 + 0.90  # MiiArt.LEG + TORSO: where the channel's body has its shoulders, in head units
YAW = {'F': 0.0, 'L': -45.0, 'R': 45.0, 'B': 180.0}
SETS = {'lo': {'px': 80, 'ss': 3, 'views': 'FLRB'}, 'hi': {'px': 320, 'ss': 2, 'views': 'F'}}
HI_FRAMES = ('s',)

# The skeleton's axes in the files (Z up, facing -y): x is the Mii's left, so arms hang by turning about y and
# swing forward and back about x.
SIDE, DEPTH = (1, 0, 0), (0, 1, 0)
ARM_DOWN = 72.0
WALK = 6
FRAMES = ['s'] + ['w%d' % i for i in range(WALK)] + ['d0', 'd1', 'd2'] + ['v0', 'v1', 'v2']

# Wave: the Mii's left arm (screen right from the front, like MiiArt) raised this far from hanging.
WAVE = [134.0, 150.0, 166.0]


def moves(frame):
    """The joint turns for a frame, parents first."""
    arm_l, arm_r = ARM_DOWN, ARM_DOWN
    swing_l = swing_r = leg_l = leg_r = knee_l = knee_r = 0.0
    splay = 0.0
    if frame.startswith('w'):
        t = 2 * np.pi * int(frame[1:]) / WALK
        s = np.sin(t)
        leg_l, leg_r = 24 * s, -24 * s
        knee_l, knee_r = 18 * max(0.0, -np.sin(t - 0.6)), 18 * max(0.0, np.sin(t - 0.6))
        swing_l, swing_r = -18 * s, 18 * s
    elif frame.startswith('d'):
        k = int(frame[1:]) - 1
        arm_l = arm_r = ARM_DOWN - 18
        leg_l, leg_r = 10 * k, -10 * k
        splay = 6.0
        knee_l = knee_r = 8.0
    elif frame.startswith('v'):
        arm_l = 90.0 - WAVE[int(frame[1:])]
    out = [('L_shoulder', DEPTH, arm_l), ('R_shoulder', DEPTH, -arm_r),
           ('L_shoulder', SIDE, swing_l), ('R_shoulder', SIDE, swing_r),
           ('L_elbow', SIDE, -8.0), ('R_elbow', SIDE, -8.0),
           ('L_leg', SIDE, leg_l), ('R_leg', SIDE, leg_r),
           ('L_leg', DEPTH, -splay), ('R_leg', DEPTH, splay),
           ('L_knee', SIDE, -knee_l), ('R_knee', SIDE, -knee_r)]
    return [m for m in out if m[2]]


# ---- textures ---------------------------------------------------------------------------------------------------

def _img(path, mode='RGBA'):
    return np.asarray(Image.open(path).convert(mode), float) / 255.0


class Look:
    """An outfit's colour texture and its favourite-colour and skin masks, whichever way they were exported."""

    def __init__(self, dae_path):
        d = os.path.dirname(dae_path)
        stem = re.sub(r'^body_', '', os.path.splitext(os.path.basename(dae_path))[0])
        self.base = _img(os.path.join(d, stem + '_0.png'))
        old_msk, old_skin = os.path.join(d, stem + '_MSK.png'), os.path.join(d, stem + '_1.png')
        new_skin, new_fav = os.path.join(d, stem + '_1_r.png'), os.path.join(d, stem + '_1_g.png')
        h, w = self.base.shape[:2]
        zero = np.zeros((h, w))
        if os.path.exists(old_msk):
            self.fav = _img(old_msk, 'L')
            self.skin = _img(old_skin, 'L') if os.path.exists(old_skin) else zero
        else:
            self.fav = _img(new_fav, 'L') if os.path.exists(new_fav) else zero
            self.skin = _img(new_skin, 'L') if os.path.exists(new_skin) else zero
        # Pants of the plain clothes: the channel's favourites wear red ones (MiiArt does the same).
        self.size = (h, w)

    def sample(self, uv):
        h, w = self.size
        mir = lambda x: np.where(np.mod(x, 2) <= 1, np.mod(x, 2), 2 - np.mod(x, 2))
        u = mir(uv[..., 0])
        v = 1 - mir(uv[..., 1])
        yi, xi = (v * (h - 1)).round().astype(int), (u * (w - 1)).round().astype(int)
        return self.base[yi, xi], self.fav[yi, xi], self.skin[yi, xi]


# ---- rendering --------------------------------------------------------------------------------------------------

def head_units(model):
    """Head units per model unit and the model's ground height, from the rest pose."""
    rest = model.pose(model.bends(moves('s')))
    ground = min(m.V[:, 1].min() for m in rest)
    shoulder = model.joint_pos('L_shoulder')[1] - ground
    return SHOULDER_Y / shoulder, ground


def render(model, look, frame, view, st, k, ground):
    meshes = model.pose(model.bends(moves(frame)))
    px, ss = SETS[st]['px'], SETS[st]['ss']
    yaw = YAW[view]
    a = np.radians(yaw)
    allV = np.concatenate([m.V for m in meshes])
    z = -np.sin(a) * allV[:, 0] + np.cos(a) * allV[:, 2]
    L, R = z.min() * k - 0.05, z.max() * k + 0.05
    T, B = -(allV[:, 1].max() - ground) * k - 0.05, -(allV[:, 1].min() - ground) * k + 0.05
    w, h = int(np.ceil((R - L) * px)), int(np.ceil((B - T) * px))
    sc = px * ss * k
    cam = Cam(sc, L / k, ground - T / k, w * ss, h * ss, yaw)
    f = Frame(w * ss, h * ss)
    for i, m in enumerate(meshes):
        raster(f, cam, m, oid_base=i)
    cov = f.oid >= 0
    n = unit_normals(f)
    shade = 0.64 + 0.44 * np.clip(n @ LIGHT, 0, 1)
    base, fav, skin = look.sample(f.uv)
    col = np.clip(base[..., :3] * shade[..., None], 0, 1)
    lum = base[..., :3].mean(axis=2) * shade / SHADE_MAX

    def down(x):
        return x.reshape(h, ss, w, ss, *x.shape[2:]).mean(axis=(1, 3))

    c = cov.astype(float)
    a_c = down(c)
    wsum = np.maximum(a_c, 1e-9)
    rgb = down(col * c[..., None]) / wsum[..., None]
    lum_d = down(lum * c) / wsum
    t_a = down(fav * c)
    s_a = down(skin * c)
    layers = {
        'c': np.dstack([rgb, a_c]),
        't': np.dstack([lum_d, np.zeros_like(lum_d), np.zeros_like(lum_d), t_a]),
        's': np.dstack([lum_d, np.zeros_like(lum_d), np.zeros_like(lum_d), s_a]),
    }
    return layers, (L, T), px


def save_layers(prefix, layers, origin, px, meta):
    a = layers['c'][..., 3]
    ys, xs = np.nonzero(a > 0.002)
    if len(xs) == 0:
        return
    y0, y1, x0, x1 = ys.min(), ys.max() + 1, xs.min(), xs.max() + 1
    o = [round(origin[0] + x0 / px, 5), round(origin[1] + y0 / px, 5)]
    for key, arr in layers.items():
        crop = np.clip(arr[y0:y1, x0:x1], 0, 1)
        if key != 'c' and crop[..., 3].max() < 0.004:
            continue
        name = prefix + '_' + key
        path = OUT + name + '.png'
        os.makedirs(os.path.dirname(path), exist_ok=True)
        px8 = (crop * 255 + 0.5).astype(np.uint8)
        px8[px8[..., 3] == 0, :3] = 0          # hidden pixels compress to nothing
        if key != 'c':
            px8[..., 1:3] = 0                    # tint layers use red only (MiiSprites' shade filter)
        # A 256-colour palette keeps the pack about a quarter the size, with no visible loss at plaza scale.
        Image.fromarray(px8, 'RGBA').quantize(256, method=Image.Quantize.FASTOCTREE).save(path, optimize=True)
        meta[name] = o


# ---- outfits ----------------------------------------------------------------------------------------------------

def outfits():
    """[(id, name, group, male dae, female dae)] from the extracted downloads, the plain clothes first."""
    found = []
    for folder in sorted(glob.glob(SRC + '*/')):
        daes = [p for p in glob.glob(folder + '**/*.dae', recursive=True)
                if 'shadow' not in p.lower() and 'headwear' not in os.path.basename(p).lower()]
        if not daes:
            continue
        male = [p for p in daes if not re.search(r'F\.dae$', p)]
        fem = [p for p in daes if re.search(r'F\.dae$', p)]
        m = sorted(male)[0] if male else sorted(fem)[0]
        f = sorted(fem)[0] if fem else m
        title = os.path.basename(folder.rstrip('/'))
        group, _, name = title.partition(' - ')
        name = re.sub(r'^(\d+|SP)\s+', '', name) or title
        if group.startswith('Characters'):
            group, name = '', 'Plain clothes'
        else:
            group = group.replace('Clothing (', '').rstrip(')')
        oid = re.sub(r'[^a-z0-9]+', '_', (group + ' ' + name).lower()).strip('_') or 'plain'
        found.append((oid if group else 'plain', name, group, m, f))
    found.sort(key=lambda o: (o[2] != '', o[2], o[1]))
    return found


def job(args):
    oid, gender, path = args
    model = Model(path)
    look = Look(path)
    k, ground = head_units(model)
    meta = {}
    for st, cfg in SETS.items():
        for frame in FRAMES if st == 'lo' else HI_FRAMES:
            for view in cfg['views']:
                layers, origin, px = render(model, look, frame, view, st, k, ground)
                save_layers('%s/body/%s%s/%s_%s' % (st, oid, gender, frame, view), layers, origin, px, meta)
    return meta


def main():
    if len(sys.argv) > 1 and sys.argv[1] == '--preview':
        return preview(sys.argv[2], sys.argv[3])
    if not os.path.isdir(SRC):
        print('no Tomodachi Life sources: bodies stay drawn in code')
        json.dump({'sprites': {}, 'outfits': []}, open(OUT + 'metabody.json', 'w'))
        return
    found = outfits()
    jobs = []
    for oid, name, group, m, f in found:
        jobs.append((oid, '', m))
        if f != m:
            jobs.append((oid, 'F', f))
    sprites = {}
    with multiprocessing.Pool(max(1, (os.cpu_count() or 2) - 1)) as pool:
        for i, meta in enumerate(pool.imap_unordered(job, jobs)):
            sprites.update(meta)
            print('\rbodies %d/%d' % (i + 1, len(jobs)), end='', flush=True)
    print()
    out = [{'id': oid, 'name': name, 'group': group, 'female': f != m} for oid, name, group, m, f in found]
    json.dump({'sprites': sprites, 'outfits': out, 'frames': {'walk': WALK, 'dangle': 3, 'wave': 3}},
              open(OUT + 'metabody.json', 'w'))
    print(len(out), 'outfits,', len(sprites), 'sprites')


def preview(folder, out):
    daes = [p for p in glob.glob(os.path.join(folder, '**/*.dae'), recursive=True)
            if 'shadow' not in p.lower() and 'headwear' not in p.lower()]
    path = sorted(daes)[0]
    model, look = Model(path), Look(path)
    k, ground = head_units(model)
    fav, skin = np.array([0.82, 0.12, 0.08]), np.array([1.0, 0.83, 0.68])
    tiles = []
    for view in 'FLRB':
        row = []
        for frame in FRAMES:
            layers, _, _ = render(model, look, frame, view, 'lo', k, ground)
            c = layers['c'][..., :3]
            for key, col in (('t', fav), ('s', skin)):
                a = layers[key][..., 3:4]
                c = c * (1 - a) + layers[key][..., 0:1] * SHADE_MAX * col * a
            row.append(np.dstack([c, layers['c'][..., 3]]))
        tiles.append(row)
    W = max(t.shape[1] for r in tiles for t in r) + 6
    H = max(t.shape[0] for r in tiles for t in r) + 6
    sheet = Image.new('RGBA', (W * len(FRAMES), H * 4), (70, 70, 70, 255))
    for j, r in enumerate(tiles):
        for i, t in enumerate(r):
            im = Image.fromarray((np.clip(t, 0, 1) * 255).astype(np.uint8), 'RGBA')
            sheet.paste(im, (i * W, j * H + H - t.shape[0] - 3), im)
    sheet.save(out)
    print('k', round(k, 3), 'ground', round(ground, 3))


if __name__ == '__main__':
    main()
