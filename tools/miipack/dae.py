"""Loads the skinned Tomodachi Life body and clothing models (COLLADA .dae, as The Models Resource exports them)
and poses them.

A Model has its skeleton (joint names, parents, rest transforms, inverse bind matrices) and its parts, each with
positions and normals in bind space, UVs, triangles and up to four joint weights per vertex. pose() bends joints by
extra local rotations and returns r3d meshes in the pack's model space: y up, -x toward the viewer, z sideways.
"""
import os
import urllib.parse
import xml.etree.ElementTree as ET

import numpy as np

from r3d import Mesh

C = '{http://www.collada.org/2005/11/COLLADASchema}'


def _floats(el):
    return np.array(el.text.split(), dtype=np.float64) if el is not None and el.text else np.zeros(0)


def _ints(el):
    return np.array(el.text.split(), dtype=np.int64) if el is not None and el.text else np.zeros(0, np.int64)


def _matrix(el):
    return _floats(el).reshape(4, 4)


def rot(axis, deg):
    """4x4 rotation about a unit axis (x, y or z given as 'x'/'y'/'z' or a 3-vector)."""
    if isinstance(axis, str):
        axis = {'x': (1, 0, 0), 'y': (0, 1, 0), 'z': (0, 0, 1)}[axis]
    a = np.asarray(axis, float)
    a = a / np.linalg.norm(a)
    t = np.radians(deg)
    c, s = np.cos(t), np.sin(t)
    x, y, z = a
    R = np.array([[c + x * x * (1 - c), x * y * (1 - c) - z * s, x * z * (1 - c) + y * s],
                  [y * x * (1 - c) + z * s, c + y * y * (1 - c), y * z * (1 - c) - x * s],
                  [z * x * (1 - c) - y * s, z * y * (1 - c) + x * s, c + z * z * (1 - c)]])
    M = np.eye(4)
    M[:3, :3] = R
    return M


class Part:
    pass


class Model:
    def __init__(self, path):
        self.path = path
        self.dir = os.path.dirname(path)
        root = ET.parse(path).getroot()
        up = root.find(C + 'asset/' + C + 'up_axis')
        self.z_up = up is not None and up.text.strip() == 'Z_UP'
        self.images = {}
        for im in root.iter(C + 'image'):
            f = im.find(C + 'init_from')
            if f is not None and f.text:
                self.images[im.get('id')] = os.path.join(self.dir, urllib.parse.unquote(f.text.strip()))
        self.material_image = self._materials(root)
        self._skeleton(root)
        # Some exports say Z_UP but are stored Y-up (no root rotation): trust where the head is instead.
        head = self.index.get('head')
        if head is not None:
            h = self.rest_world[head][:3, 3]
            self.z_up = abs(h[2]) >= abs(h[1])
        geoms = {g.get('id'): g for g in root.iter(C + 'geometry')}
        ctrls = {c.get('id'): c for c in root.iter(C + 'controller')}
        self.parts = []
        for node in root.iter(C + 'node'):
            ic = node.find(C + 'instance_controller')
            if ic is None:
                continue
            ctrl = ctrls[ic.get('url')[1:]]
            skin = ctrl.find(C + 'skin')
            geom = geoms[skin.get('source')[1:]]
            binds = {b.get('symbol'): b.get('target')[1:] for b in ic.iter(C + 'instance_material')}
            for p in self._parts(geom, skin, binds):
                p.name = node.get('name') or node.get('id')
                self._fix_bind(p)
                self.parts.append(p)

    # ---- materials: material id -> texture file ---------------------------------------------------------------

    def _materials(self, root):
        effects = {}
        for e in root.iter(C + 'effect'):
            surfaces = {}
            samplers = {}
            for np_ in e.iter(C + 'newparam'):
                s = np_.find(C + 'surface')
                if s is not None:
                    f = s.find(C + 'init_from')
                    surfaces[np_.get('sid')] = f.text.strip() if f is not None and f.text else None
                s2 = np_.find(C + 'sampler2D')
                if s2 is not None:
                    src = s2.find(C + 'source')
                    samplers[np_.get('sid')] = src.text.strip() if src is not None and src.text else None
            img = None
            diff = e.find('.//' + C + 'diffuse')
            tex = diff.find(C + 'texture') if diff is not None else None
            if tex is None:
                tex = next(e.iter(C + 'texture'), None)
            if tex is not None:
                t = tex.get('texture')
                img = surfaces.get(samplers.get(t)) if t in samplers else t
            effects[e.get('id')] = img
        out = {}
        for m in root.iter(C + 'material'):
            ie = m.find(C + 'instance_effect')
            img = effects.get(ie.get('url')[1:]) if ie is not None else None
            out[m.get('id')] = self.images.get(img)
        return out

    # ---- skeleton ---------------------------------------------------------------------------------------------

    def _skeleton(self, root):
        self.joints = []        # names in scene order
        self.sids = []          # the skins name joints by these
        self.parent = []
        self.local = []
        def walk(node, parent):
            idx = parent
            if node.get('type') == 'JOINT':
                m = node.find(C + 'matrix')
                M = _matrix(m) if m is not None else np.eye(4)
                for t in node.findall(C + 'translate'):
                    T = np.eye(4)
                    T[:3, 3] = _floats(t)
                    M = M @ T
                for r in node.findall(C + 'rotate'):
                    v = _floats(r)
                    M = M @ rot(v[:3], v[3])
                self.joints.append(node.get('name') or node.get('sid'))
                self.sids.append(node.get('sid'))
                self.parent.append(parent)
                self.local.append(M)
                idx = len(self.joints) - 1
            for ch in node.findall(C + 'node'):
                walk(ch, idx)
        for vs in root.iter(C + 'visual_scene'):
            for n in vs.findall(C + 'node'):
                walk(n, -1)
        self.index = {n: i for i, n in enumerate(self.joints)}
        self.index.update({n: i for i, n in enumerate(self.sids) if n and n not in self.index})
        self.rest_world = self.world({})

    def world(self, bend):
        """World matrix of each joint with extra local rotations: bend maps joint name -> 4x4 applied after rest."""
        W = [None] * len(self.joints)
        for i, (p, L) in enumerate(zip(self.parent, self.local)):
            M = L @ bend[self.joints[i]] if self.joints[i] in bend else L
            W[i] = M if p < 0 else W[p] @ M
        return W

    # ---- parts ------------------------------------------------------------------------------------------------

    def _parts(self, geom, skin, binds):
        mesh = geom.find(C + 'mesh')
        sources = {s.get('id'): s for s in mesh.findall(C + 'source')}
        def arr(sid):
            s = sources[sid]
            fa = s.find(C + 'float_array')
            acc = s.find('.//' + C + 'accessor')
            stride = int(acc.get('stride', 1))
            return _floats(fa).reshape(-1, stride)
        verts = mesh.find(C + 'vertices')
        vpos = {i.get('semantic'): i.get('source')[1:] for i in verts.findall(C + 'input')}
        P = arr(vpos['POSITION'])

        # Skin: bind shape, joints, inverse binds and weights per position.
        bsm = skin.find(C + 'bind_shape_matrix')
        BS = _matrix(bsm) if bsm is not None else np.eye(4)
        sk_sources = {s.get('id'): s for s in skin.findall(C + 'source')}
        jin = {i.get('semantic'): i.get('source')[1:] for i in skin.find(C + 'joints').findall(C + 'input')}
        jnames = sk_sources[jin['JOINT']].find(C + 'Name_array').text.split()
        ibm = _floats(sk_sources[jin['INV_BIND_MATRIX']].find(C + 'float_array')).reshape(-1, 4, 4)
        vw = skin.find(C + 'vertex_weights')
        wins = {i.get('semantic'): (i.get('source')[1:], int(i.get('offset'))) for i in vw.findall(C + 'input')}
        wsrc = _floats(sk_sources[wins['WEIGHT'][0]].find(C + 'float_array'))
        vcount = _ints(vw.find(C + 'vcount'))
        v = _ints(vw.find(C + 'v'))
        stride = max(o for _, o in wins.values()) + 1
        J = np.zeros((len(P), 4), np.int64)
        Wt = np.zeros((len(P), 4))
        k = 0
        jmap = [self.index.get(n, -1) for n in jnames]
        for vi, n in enumerate(vcount):
            pairs = []
            for _ in range(n):
                ji = v[k + wins['JOINT'][1]]
                wi = v[k + wins['WEIGHT'][1]]
                pairs.append((wsrc[wi], ji))
                k += stride
            pairs.sort(reverse=True)
            pairs = pairs[:4]
            tot = sum(w for w, _ in pairs) or 1.0
            for s, (w, ji) in enumerate(pairs):
                J[vi, s] = ji
                Wt[vi, s] = w / tot
        inv = ibm  # per skin joint

        out = []
        for prim in mesh:
            tag = prim.tag[len(C):]
            if tag not in ('triangles', 'polylist'):
                continue
            ins = prim.findall(C + 'input')
            off = {}
            for i in ins:
                off.setdefault(i.get('semantic'), (i.get('source')[1:], int(i.get('offset'))))
            st = max(int(i.get('offset')) for i in ins) + 1
            idx = _ints(prim.find(C + 'p')).reshape(-1, st)
            if tag == 'polylist':
                vc = _ints(prim.find(C + 'vcount'))
                tris = []
                b = 0
                for n in vc:
                    for j in range(1, n - 1):
                        tris += [idx[b], idx[b + j], idx[b + j + 1]]
                    b += n
                idx = np.array(tris).reshape(-1, st)
            pi = idx[:, off['VERTEX'][1]]
            p = Part()
            p.P = (np.c_[P[pi], np.ones(len(pi))] @ BS.T)[:, :3]
            if 'NORMAL' in off:
                N = arr(off['NORMAL'][0])
                p.N = N[idx[:, off['NORMAL'][1]]] @ BS[:3, :3].T
            elif 'NORMAL' in vpos:
                p.N = arr(vpos['NORMAL'])[pi] @ BS[:3, :3].T
            else:
                p.N = np.zeros((len(pi), 3))
            p.UV = arr(off['TEXCOORD'][0])[idx[:, off['TEXCOORD'][1]], :2] if 'TEXCOORD' in off else np.zeros((len(pi), 2))
            p.J = J[pi]
            p.W = Wt[pi]
            p.jmap = jmap
            p.inv = inv
            p.texture = self.material_image.get(binds.get(prim.get('material'), prim.get('material')))
            p.tri = np.arange(len(pi)).reshape(-1, 3)
            out.append(p)
        return out

    def _fix_bind(self, p):
        """Some exports' inverse bind matrices belong to a skeleton turned 90 degrees from the one in the scene,
        while the mesh already matches the scene. Rest pose times inverse bind should be a plain scale (units);
        when it is a turn, take the turn out so the mesh stays put."""
        used = [s for s, j in enumerate(p.jmap) if j >= 0]
        if not used:
            return
        s0 = used[0]
        G = self.rest_world[p.jmap[s0]] @ p.inv[s0]
        R = G[:3, :3]
        k = np.cbrt(abs(np.linalg.det(R))) or 1.0
        if np.allclose(R, np.eye(3) * k, atol=1e-3 * k):
            return
        fix = np.linalg.inv(G) @ np.diag([k, k, k, 1.0])
        p.inv = np.array([m @ fix for m in p.inv])

    # ---- posing -----------------------------------------------------------------------------------------------

    def pose(self, bend=None, parts=None):
        """r3d meshes (one per part, with .texture) for the pose; bend: joint name -> 4x4 local rotation."""
        W = self.world(bend or {})
        meshes = []
        for p in self.parts if parts is None else parts:
            skinM = np.array([W[j] @ p.inv[s] if j >= 0 else np.eye(4) for s, j in enumerate(p.jmap)])
            Ph = np.c_[p.P, np.ones(len(p.P))]
            V = np.zeros((len(p.P), 3))
            N = np.zeros((len(p.P), 3))
            for s in range(4):
                M = skinM[p.J[:, s]]
                w = p.W[:, s:s + 1]
                V += w * np.einsum('nij,nj->ni', M, Ph)[:, :3]
                N += w * np.einsum('nij,nj->ni', M[:, :3, :3], p.N)
            m = Mesh()
            m.V = to_pack(V, self.z_up)
            m.N = to_pack(N, self.z_up)
            m.T = p.UV
            n = len(p.tri)
            t = np.stack([p.tri, p.tri, p.tri], axis=2)
            m.objs = [{'name': p.name, 'tri': t.reshape(n, 3, 3), 'mtl': [p.texture] * n}]
            m.texture = p.texture
            meshes.append(m)
        return meshes

    def axis(self, name):
        """The body's axes in the file's space: 'side' toward the Mii's left, 'depth' toward its back."""
        if name == 'side':
            return (1.0, 0.0, 0.0)
        if name == 'depth':
            return (0.0, 1.0, 0.0) if self.z_up else (0.0, 0.0, -1.0)
        return name

    def bends(self, moves):
        """Turns [(joint, axis, degrees)] into local rotations for pose(). An axis is 'side', 'depth' or a vector
        in the file's own space.

        Each move turns the joint (and everything under it) about the axis through the joint, on top of the moves
        before it, so list parents before their children."""
        bend = {}
        for name, axis, deg in moves:
            axis = self.axis(axis)
            W = self.world(bend)[self.index[name]]
            a = np.linalg.inv(W[:3, :3]) @ np.asarray(axis, float)
            prev = bend.get(name, np.eye(4))
            bend[name] = prev @ rot(a / np.linalg.norm(a), deg)
        return bend

    def joint_pos(self, name, bend=None):
        W = self.world(bend or {})
        return to_pack(W[self.index[name]][:3, 3][None], self.z_up)[0]


def to_pack(v, z_up):
    """Model space to the pack's: y up, the model's front (-y in a Z-up file) toward the viewer (-x)."""
    v = np.asarray(v, float)
    if z_up:
        # Z-up files face -y: x right, y away, z up  ->  pack (x toward camera negative, y up, z right).
        return np.stack([v[:, 1], v[:, 2], v[:, 0]], axis=1)
    return np.stack([-v[:, 2], v[:, 1], v[:, 0]], axis=1)
