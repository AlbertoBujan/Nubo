#!/usr/bin/env python3
"""Genera app/src/main/assets/aemet_municipios.bin, los municipios de AEMET.

De cada uno guarda el código INE, las coordenadas y la zona de aviso. Salen del
maestro de AEMET OpenData, que pide clave: se lee de un JSON con el campo "key".

    tools/aemet-municipios.py aemet-key.json app/src/main/assets/aemet_municipios.bin

Las coordenadas se guardan en diezmilésimas de grado, unos 10 m.

Formato, que lee AemetZoneService.kt. Los enteros son varint; las coordenadas,
además, zigzag y como diferencia con el municipio anterior:
    "NAM1", nº de zonas y las zonas, de 6 caracteres cada una
    nº de municipios y, por municipio, en orden de código INE:
      código INE como diferencia con el anterior, posición de su zona, lat, lon
"""
import json
import re
import sys
import urllib.request

URL = "https://opendata.aemet.es/opendata/api/maestro/municipios"
SCALE = 10000


def download(key):
    """Los dos pasos de OpenData: el primero da la dirección de los datos."""
    request = urllib.request.Request(URL, headers={"api_key": key})
    with urllib.request.urlopen(request, timeout=30) as response:
        answer = json.load(response)
    if "datos" not in answer:
        sys.exit(f"AEMET no da el maestro: {answer.get('estado')} {answer.get('descripcion')}")
    with urllib.request.urlopen(answer["datos"], timeout=60) as response:
        return json.loads(response.read().decode("iso-8859-1"))


def varint(out, value):
    while value > 127:
        out.append(value & 127 | 128)
        value >>= 7
    out.append(value)


def signed(out, value):
    varint(out, value << 1 if value >= 0 else (-value << 1) - 1)


def degrees(value):
    return round(float(value.replace(",", ".")) * SCALE)


def main(key_file, target):
    with open(key_file, encoding="utf-8") as f:
        master = download(json.load(f)["key"])

    towns = []
    for item in master:
        ine, zone = item["id"].removeprefix("id"), item["zona_comarcal"].strip()
        # Un municipio sin zona se quedaría sin avisos: mejor no generar nada.
        if not re.fullmatch(r"[0-9]{5}", ine) or not re.fullmatch(r"[0-9]{6}", zone):
            sys.exit(f"registro inesperado: {item['id']!r}, zona {zone!r}")
        towns.append((int(ine), zone, degrees(item["latitud_dec"]), degrees(item["longitud_dec"])))
    towns.sort()
    if len({town[0] for town in towns}) != len(towns):
        sys.exit("hay códigos INE repetidos")

    zones = sorted({town[1] for town in towns})
    out = bytearray(b"NAM1")
    varint(out, len(zones))
    out += "".join(zones).encode()
    varint(out, len(towns))
    last_ine = last_lat = last_lon = 0
    for ine, zone, lat, lon in towns:
        varint(out, ine - last_ine)
        varint(out, zones.index(zone))
        signed(out, lat - last_lat)
        signed(out, lon - last_lon)
        last_ine, last_lat, last_lon = ine, lat, lon

    with open(target, "wb") as f:
        f.write(out)
    print(f"{len(towns)} municipios, {len(zones)} zonas, {len(out)} bytes")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(*sys.argv[1:])
