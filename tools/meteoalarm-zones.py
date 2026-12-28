#!/usr/bin/env python3
"""Genera app/src/main/assets/meteoalarm_zones.bin, las zonas de aviso de MeteoAlarm.

Los originales (31 MB) los publica MeteoAlarm en
https://gitlab.com/meteoalarm-pm-group/documents, con la fecha en el nombre:

    tools/meteoalarm-zones.py MeteoAlarm_Geocodes_<fecha>.json \\
        MeteoAlarm_Geocodes-Aliases_<fecha>.csv app/src/main/assets/meteoalarm_zones.bin

Los contornos se simplifican a unos 0,6 km y se guardan en milésimas de grado.
España se queda fuera: sus avisos son los de AEMET.

Formato, que lee MeteoAlarmZones.kt. Los enteros son varint; las coordenadas,
además, zigzag y como diferencia con el punto anterior del mismo anillo:
    "NMZ1", nº de zonas y, por zona:
      país, nº de códigos, códigos «TIPO:CÓDIGO»  (textos: longitud + UTF-8)
      nº de anillos y, por anillo: nº de puntos, (lon, lat)...
"""
import csv
import json
import sys

TOLERANCE = 0.005
SCALE = 1000
# Los WARNCELL solo existen en Alemania, que ya publica con EMMA_ID.
ALIAS_TYPES = {"NUTS2", "NUTS3", "CISORP", "FIPS"}


def simplify(points):
    """Douglas-Peucker, con pila para no agotar la recursión."""
    keep = {0, len(points) - 1}
    stack = [(0, len(points) - 1)]
    while stack:
        a, b = stack.pop()
        ax, ay = points[a]
        dx, dy = points[b][0] - ax, points[b][1] - ay
        length = dx * dx + dy * dy
        worst, index = TOLERANCE ** 2, None
        for i in range(a + 1, b):
            x, y = points[i][0] - ax, points[i][1] - ay
            t = max(0, min(1, (x * dx + y * dy) / length)) if length else 0
            distance = (x - t * dx) ** 2 + (y - t * dy) ** 2
            if distance > worst:
                worst, index = distance, i
        if index is not None:
            keep.add(index)
            stack += [(a, index), (index, b)]
    return [points[i] for i in sorted(keep)]


def varint(out, value):
    while value > 127:
        out.append(value & 127 | 128)
        value >>= 7
    out.append(value)


def text(out, value):
    data = value.encode()
    varint(out, len(data))
    out += data


def rings_of(geometry):
    polygons = geometry["coordinates"]
    if geometry["type"] == "Polygon":
        polygons = [polygons]
    for polygon in polygons:
        for ring in polygon:
            points = simplify([(p[0], p[1]) for p in ring])
            # Un islote menor que la tolerancia se queda sin área.
            if len(points) >= 4:
                yield [(round(x * SCALE), round(y * SCALE)) for x, y in points]


def main(geocodes, aliases, target):
    by_code = {}
    with open(aliases, encoding="utf-8") as f:
        for row in csv.DictReader(f):
            if row["ALIAS_TYPE"] in ALIAS_TYPES:
                by_code.setdefault(row["CODE"], []).append(
                    f'{row["ALIAS_TYPE"]}:{row["ALIAS_CODE"]}')

    with open(geocodes, encoding="utf-8") as f:
        features = json.load(f)["features"]

    zones, body = 0, bytearray()
    for feature in features:
        properties = feature["properties"]
        if properties["country"] == "ES":
            continue
        rings = list(rings_of(feature["geometry"]))
        if not rings:
            print("sin contorno:", properties["code"], file=sys.stderr)
            continue
        zones += 1
        text(body, properties["country"])
        codes = [f'{properties["type"]}:{properties["code"]}']
        codes += by_code.get(properties["code"], [])
        varint(body, len(codes))
        for code in codes:
            text(body, code)
        varint(body, len(rings))
        for ring in rings:
            varint(body, len(ring))
            last_x = last_y = 0
            for x, y in ring:
                for delta in (x - last_x, y - last_y):
                    varint(body, delta << 1 if delta >= 0 else (-delta << 1) - 1)
                last_x, last_y = x, y

    out = bytearray(b"NMZ1")
    varint(out, zones)
    with open(target, "wb") as f:
        f.write(out + body)
    print(f"{zones} zonas, {len(out) + len(body)} bytes")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
