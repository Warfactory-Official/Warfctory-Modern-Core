"""Overlapping coplanar faces apart, open boxes with both sides of their walls."""
from collections import defaultdict

import numpy as np

STEP = .0018
REACH = 40


def overlap(a, b):
    """Convex polygons in the plane touch by more than a line (separating axes)."""
    for p in (a, b):
        for u, v in zip(p, np.roll(p, -1, 0)):
            axis = np.array((v[1] - u[1], u[0] - v[0]))
            size = np.hypot(*axis)
            if size < 1e-9:
                continue
            s, t = a @ axis / size, b @ axis / size
            if s.max() < t.min() + 1e-4 or t.max() < s.min() + 1e-4:
                return False
    return True


def settle(m, *together):
    """Later faces of a node, or of nodes drawn in one place, move out along their normal; the shape they belong to stays closed."""
    group = {n: names[0] for names in together for n in names}
    planes, shifts = defaultdict(list), {}
    for i, f in enumerate(m.faces):
        n = f[3] / np.linalg.norm(f[3])
        corners = np.array(f[2])
        axis = np.argmax(np.abs(n))
        flat = corners[:, [k for k in range(3) if k != axis]]
        d = start = corners[0] @ n
        kin = planes[(group.get(f[0], f[0]), *np.round(n, 2) + 0.)]
        near = sorted(e for e, p in kin if abs(e - d) < .05 and overlap(p, flat))
        for e in near:
            if abs(e - d) < STEP * .95:
                d = e + STEP
        kin.append((d, flat))
        if d != start:
            shifts[i] = n * (d - start)
    corners = [np.array(f[2]) for f in m.faces]
    pulls = defaultdict(list)
    for i, shift in shifts.items():
        for k in range(max(0, i - REACH), min(len(corners), i + REACH + 1)):
            if m.faces[k][0] == m.faces[i][0]:
                for q in np.flatnonzero((np.abs(corners[k][:, None] - corners[i][None]).max(-1) < 1e-6).any(1)):
                    if not any(np.allclose(shift, s) for s in pulls[k, q]):
                        pulls[k, q].append(shift)
    for (k, q), pull in pulls.items():
        corners[k][q] += sum(pull)
    for k in {k for k, _ in pulls}:
        m.faces[k] = (*m.faces[k][:2], list(corners[k]), *m.faces[k][3:])
    return len(shifts)


def tub(m, node, lo, hi, colours, paint, wall=.03, inside=None):
    """Box without a lid."""
    (x0, y0, z0), (x1, y1, z1) = lo, hi
    m.box(node, (x0, y0, z0), (x1, y0 + wall, z1), colours, paint)
    for a, b in (((x0, y0, z0), (x1, y1, z0 + wall)), ((x0, y0, z1 - wall), (x1, y1, z1)),
                 ((x0, y0, z0 + wall), (x0 + wall, y1, z1 - wall)), ((x1 - wall, y0, z0 + wall), (x1, y1, z1 - wall))):
        m.box(node, a, b, colours, paint)


def sweep(m, node, points, across, normals, wide, deep, colours, paint):
    """Closed bar along a path; across, normals: one direction a point, or one for all."""
    points = np.asarray(points, float)
    across, normals = np.broadcast_to(across, points.shape), np.broadcast_to(normals, points.shape)
    rings = []
    for k, p in enumerate(points):
        d = points[min(k + 1, len(points) - 1)] - points[max(k - 1, 0)]
        d /= np.linalg.norm(d)
        a = across[k] - d * (across[k] @ d)
        a /= np.linalg.norm(a)
        n = np.cross(a, d)
        n *= np.sign(n @ normals[k])
        rings.append([p + a * wide / 2 * i + n * deep / 2 * j for i, j in ((-1, -1), (1, -1), (1, 1), (-1, 1))])
    for r, s in zip(rings, rings[1:]):
        middle = (np.mean(r, 0) + np.mean(s, 0)) / 2
        for q in range(4):
            quad = [r[q - 1], r[q], s[q], s[q - 1]]
            n = np.cross(quad[1] - quad[0], quad[3] - quad[0])
            n /= np.linalg.norm(n)
            if n @ (np.mean(quad, 0) - middle) < 0:
                n, quad = -n, [quad[1], quad[0], quad[3], quad[2]]
            m.face(node, (deep, wide)[q % 2], np.linalg.norm(np.mean(s, 0) - np.mean(r, 0)), colours, paint, quad, n)
    for ring, inner in ((rings[0], rings[1]), (rings[-1], rings[-2])):
        n = np.mean(ring, 0) - np.mean(inner, 0)
        m.face(node, wide, deep, colours, paint, ring, n / np.linalg.norm(n))


def lining(m, node, rings, colours, paint, sides, at):
    """Inner side of a prism, rings as there."""
    start = len(m.faces)
    m.prism(node, rings, colours, paint, sides, at=at)
    for i in range(start, len(m.faces)):
        f = m.faces[i]
        m.faces[i] = (*f[:2], f[2][::-1], -f[3], *f[4:])
