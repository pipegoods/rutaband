#!/usr/bin/env python3
"""Genera roads.bin: límites, cámaras, resaltos y cruces de tren de Colombia, desde OpenStreetMap.

Uso (requiere `pip install osmium`):
    curl -LO https://download.geofabrik.de/south-america/colombia-latest.osm.pbf
    python scripts/build-roads.py colombia-latest.osm.pbf android/roads/src/main/assets/roads.bin

Formato (big endian). El país se divide en celdas de 0,01 grados:
    "RBR1", int celdas, celdas x (int fila, int columna, int posición), y luego cada celda:
    ushort tramos, tramos x (ubyte límite ida, ubyte límite vuelta, ubyte sentido único, ubyte puntos, puntos x (short lat, short lon))
    ushort avisos, avisos x (ubyte tipo, ubyte límite, ubyte rumbo/2 o 255, short lat, short lon)
Las coordenadas son millonésimas de grado desde la esquina de la celda. Límite 0 significa "sin dato".
"""
import collections
import math
import struct
import sys

import osmium

ROADS = {'motorway', 'trunk', 'primary', 'secondary', 'tertiary', 'unclassified', 'residential', 'living_street', 'service',
         'motorway_link', 'trunk_link', 'primary_link', 'secondary_link', 'tertiary_link'}
CELL = 10_000        # millonésimas de grado
FINE = 500           # unos 55 m, para saber qué vías sin dato están junto a una que sí lo tiene
MAX_STEP = 4_000     # los tramos largos se parten para que caigan en la celda correcta
CAMERA, BUMP, RAIL = 1, 2, 3


def limit(value):
    try:
        number = int(value.lower().replace('km/h', '').strip())
    except (AttributeError, ValueError):
        return 0
    return number if 10 <= number <= 120 else 0


def heading(tags):
    try:
        return round(float(tags.get('camera:direction') or tags.get('direction')) % 360 / 2) % 180
    except (TypeError, ValueError):
        return 255


def split(points):
    out = [points[0]]
    for a, b in zip(points, points[1:]):
        steps = max(1, math.ceil(max(abs(b[0] - a[0]), abs(b[1] - a[1])) / MAX_STEP))
        out += [(a[0] + (b[0] - a[0]) * i // steps, a[1] + (b[1] - a[1]) * i // steps) for i in range(1, steps + 1)]
    return out


def fine(points):
    """Celdas finas que toca la línea, muestreada cada medio paso."""
    cells = set()
    for a, b in zip(points, points[1:]):
        steps = max(1, math.ceil(max(abs(b[0] - a[0]), abs(b[1] - a[1])) / (FINE // 2)))
        for i in range(steps + 1):
            cells.add(((a[0] + (b[0] - a[0]) * i // steps) // FINE, (a[1] + (b[1] - a[1]) * i // steps) // FINE))
    return cells


def main(source, target):
    runs = collections.defaultdict(list)
    alerts = collections.defaultdict(list)
    known, unknown, near = [], [], set()
    keys = osmium.filter.KeyFilter('highway', 'traffic_calming', 'railway')
    for o in osmium.FileProcessor(source).with_locations().with_filter(keys):
        tags = o.tags
        if o.is_node():
            kind = (CAMERA if tags.get('highway') == 'speed_camera' else
                    BUMP if tags.get('traffic_calming') in ('bump', 'hump', 'mini_bumps', 'table', 'dip') else
                    RAIL if tags.get('railway') == 'level_crossing' else 0)
            if kind:
                lat, lon = round(o.lat * 1e6), round(o.lon * 1e6)
                alerts[lat // CELL, lon // CELL].append((kind, limit(tags.get('maxspeed')), heading(tags), lat, lon))
        elif o.is_way() and tags.get('highway') in ROADS:
            points = [(round(n.lat * 1e6), round(n.lon * 1e6)) for n in o.nodes if n.location.valid()]
            if len(points) < 2:
                continue
            both = tags.get('maxspeed')
            oneway = tags.get('oneway')
            if oneway == '-1':
                points.reverse()
            road = (limit(tags.get('maxspeed:forward') or both), limit(tags.get('maxspeed:backward') or both),
                    int(oneway in ('yes', '1', 'true', '-1') or tags.get('junction') == 'roundabout'), points)
            if road[0] or road[1]:
                known.append(road)
                near |= fine(points)
            else:
                unknown.append(road)
    kept = [r for r in unknown if not near.isdisjoint(fine(r[3]))]
    for forward, backward, oneway, points in known + kept:
        points = split(points)
        run, owner = [], None
        for a, b in zip(points, points[1:]):
            cell = ((a[0] + b[0]) // 2 // CELL, (a[1] + b[1]) // 2 // CELL)
            if cell != owner or len(run) == 255:
                if run:
                    runs[owner].append((forward, backward, oneway, run))
                run, owner = [a], cell
            run.append(b)
        runs[owner].append((forward, backward, oneway, run))

    body, index = bytearray(), []
    cells = sorted(runs.keys() | alerts.keys())
    for row, column in cells:
        index.append((row, column, len(body)))
        body += struct.pack('>H', len(runs[row, column]))
        for forward, backward, oneway, run in runs[row, column]:
            body += struct.pack('>BBBB', forward, backward, oneway, len(run))
            for lat, lon in run:
                body += struct.pack('>hh', lat - row * CELL, lon - column * CELL)
        body += struct.pack('>H', len(alerts[row, column]))
        for kind, value, direction, lat, lon in alerts[row, column]:
            body += struct.pack('>BBBhh', kind, value, direction, lat - row * CELL, lon - column * CELL)
    start = 8 + 12 * len(cells)
    with open(target, 'wb') as out:
        out.write(b'RBR1' + struct.pack('>i', len(cells)))
        for row, column, offset in index:
            out.write(struct.pack('>iii', row, column, start + offset))
        out.write(body)
    print(f'{len(known)} vías con límite, {len(kept)} vecinas sin dato, {sum(map(len, alerts.values()))} avisos, '
          f'{len(cells)} celdas, {(start + len(body)) / 1e6:.1f} MB')


if __name__ == '__main__':
    main(*sys.argv[1:])
