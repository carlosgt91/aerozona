#!/usr/bin/env python3
"""Líneas eléctricas de la BTN del IGN (CC-BY 4.0) -> assets/tendidos.bin

Uso: tendidos.py BTN_T_Energia.gpkg salida.bin
(el GeoPackage se baja a mano de https://centrodedescargas.cnig.es, serie BTN)

Formato: "TEN1", int32 n, y n fichas de índice {int16 lat, int16 lon (esquina SO en
medios grados), int32 posición, int32 longitud}; después un bloque zlib por cuadro.
Bloque: varint nº de líneas y, por línea: byte de tensión (1 <100 kV, 2 100-150,
3 220, 4 400, 0 desconocida), varint nº de vértices, y los vértices en zigzag-varint,
1e-5 grados, como diferencia con el anterior (el primero, con la esquina del cuadro).
Cada tramo va al cuadro de su vértice inicial. Todo en big-endian.
"""
import math
import sqlite3
import struct
import sys
import zlib

E5 = 100000


def varint(b, n):
    while n > 127:
        b.append(n & 127 | 128)
        n >>= 7
    b.append(n)


def zz(n):
    return n * 2 if n >= 0 else -n * 2 - 1


def cuadro(p):
    return p[0] // (E5 // 2), p[1] // (E5 // 2)


def escribir(lineas, salida):
    """lineas: iterable de (tensión 0-4, [(lat, lon), ...]). Devuelve (líneas, vértices)."""
    cuadros = {}
    nl = nv = 0
    for kv, pts in lineas:
        q = []
        for la, lo in pts:
            p = (round(la * E5), round(lo * E5))
            if not q or q[-1] != p:
                q.append(p)
        if len(q) < 2:
            continue
        nl += 1
        nv += len(q)
        tramo = [q[0]]
        c = cuadro(q[0])
        for p in q[1:]:
            tramo.append(p)
            if cuadro(p) != c:
                cuadros.setdefault(c, []).append((kv, tramo))
                tramo, c = [p], cuadro(p)
        if len(tramo) > 1:
            cuadros.setdefault(c, []).append((kv, tramo))
    indice, datos = bytearray(), bytearray()
    for c in sorted(cuadros):
        b = bytearray()
        # ordenadas: líneas vecinas juntas comprimen mejor y el fichero es reproducible
        ls = sorted(cuadros[c])
        varint(b, len(ls))
        for kv, q in ls:
            b.append(kv)
            varint(b, len(q))
            la, lo = c[0] * (E5 // 2), c[1] * (E5 // 2)
            for p in q:
                varint(b, zz(p[0] - la))
                varint(b, zz(p[1] - lo))
                la, lo = p
        z = zlib.compress(bytes(b), 9)
        indice += struct.pack('>hhii', c[0], c[1], len(datos), len(z))
        datos += z
    with open(salida, 'wb') as f:
        f.write(b'TEN1' + struct.pack('>i', len(cuadros)) + indice + datos)
    return nl, nv


def geometrias(blob):
    """LineString/MultiLineString (con Z o M) de un blob GeoPackage, como listas (lat, lon)."""
    if blob[:2] != b'GP':
        raise ValueError('no es una geometría GeoPackage')
    pos = 8 + {0: 0, 1: 32, 2: 48, 3: 48, 4: 64}[blob[3] >> 1 & 7]

    def leer(pos):
        e = '<' if blob[pos] else '>'
        t, = struct.unpack_from(e + 'I', blob, pos + 1)
        n, = struct.unpack_from(e + 'I', blob, pos + 5)
        pos += 9
        base = (t & 0xFFFF) % 1000
        extra = (t & 0xFFFF) // 1000
        dim = 2 + (2 if extra == 3 else 1 if extra else 0)
        if t & 0x80000000:
            dim += 1
        if t & 0x40000000:
            dim += 1
        if base == 2:
            v = struct.unpack_from('%s%dd' % (e, n * dim), blob, pos)
            return [[(v[i + 1], v[i]) for i in range(0, n * dim, dim)]], pos + 8 * n * dim
        if base == 5:
            out = []
            for _ in range(n):
                g, pos = leer(pos)
                out += g
            return out, pos
        raise ValueError('geometría inesperada: %d' % t)
    return leer(pos)[0]


def del_gpkg(ruta):
    db = sqlite3.connect('file:%s?mode=ro' % ruta, uri=True)
    tabs = db.execute("select table_name, column_name, srs_id from gpkg_geometry_columns").fetchall()
    cand = [t for t in tabs if '0710' in t[0] or 'LIN_ELEC' in t[0].upper()]
    if len(cand) != 1:
        sys.exit('no encuentro la capa 0710L entre: %s' % [t[0] for t in tabs])
    tabla, geom, srs = cand[0]
    if srs not in (4258, 4326, 4081):
        sys.exit('sistema de referencia inesperado: %s' % srs)
    cols = [c[1] for c in db.execute('pragma table_info("%s")' % tabla)]
    tens = [c for c in cols if 'TENSI' in c.upper()]
    print('capa', tabla, 'srs', srs, 'columnas', cols, file=sys.stderr)
    for kv, g in db.execute('select %s, "%s" from "%s"' % (
            '"%s"' % tens[0] if tens else 'null', geom, tabla)):
        if g is None:
            continue
        k = str(kv or '').strip().lstrip('0')
        for ln in geometrias(g):
            yield int(k) if k in ('1', '2', '3', '4') else 0, ln


if __name__ == '__main__':
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    n = escribir(del_gpkg(sys.argv[1]), sys.argv[2])
    print('%d líneas, %d vértices' % n)
