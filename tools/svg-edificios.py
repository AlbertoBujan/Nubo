#!/usr/bin/env python3
"""Convierte los dibujos de assets/edificios en Kotlin: los edificios en SceneArtData*.kt,
uno por región; los adornos en SceneDecorData.kt y lo que va entre casas en SceneGapData.kt.

    tools/svg-edificios.py
    tools/svg-edificios.py --check <fichero.svg>...   # solo comprueba, no escribe

El nombre empieza por la región (af, am, as, oc, eu, mo) si el dibujo es solo suyo.

Cada SVG va a 10 px por dp, centrado y con el suelo 6 dp por encima del borde
inferior. Sus capas son grupos con id: pared, sombra, tejado, detalles, contorno,
ventanas y nieve. En el <svg>, data-humo y data-antena dicen de qué punto
salen el humo y la luz roja. Los carámbanos cuelgan de la primera forma del tejado. Lo que el dibujo no sabe pintar es un error, para que no
desaparezca una pieza sin avisar. Los trazos salen siempre con extremos y uniones
redondeados, diga lo que diga el SVG.
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "assets/edificios"
TARGET = ROOT / "app/src/main/java/com/nubo/nubo/ui/scene/SceneArtData.kt"
DECOR_SOURCE = SOURCE / "adornos"
DECOR_TARGET = TARGET.with_name("SceneDecorData.kt")
GAP_SOURCE = SOURCE / "huecos"
GAP_TARGET = TARGET.with_name("SceneGapData.kt")
REGIONS = {"af": "Africa", "am": "America", "as": "Asia", "oc": "Oceania", "mo": "MiddleEast", "eu": "Europe"}

LAYERS = ["pared", "sombra", "tejado", "detalles", "contorno", "ventanas", "nieve"]
GROUND_PX = 60
# El aire que rodea a un adorno: el mismo que DECOR_MARGIN en SceneDecor.kt.
DECOR_MARGIN = 10
NUMBER = r"[-+]?(?:\d+\.?\d*|\.\d+)"
# Cuántos números lleva cada orden de un path.
ARGUMENTS = {"M": 2, "L": 2, "H": 1, "V": 1, "C": 6, "S": 4, "Q": 4, "T": 2, "A": 7, "Z": 0}
DOOR = "#7A4B3A"
PLANTER = "#6D9B47"
INHERITED = {
    "fill": "#000000", "fill-opacity": "1", "stroke": "none", "stroke-opacity": "1",
    "stroke-width": "1", "stroke-linecap": "butt", "stroke-linejoin": "miter",
}
GEOMETRY = {
    "path": {"d"}, "rect": {"x", "y", "width", "height", "rx"},
    "circle": {"cx", "cy", "r"}, "g": set(),
}


def number(value):
    return f"{float(value):g}"


def check_path(d):
    orders = re.findall(r"([A-Za-z])([^A-Za-z]*)", d)
    if not re.match(r"\s*[Mm]", d) or not orders:
        raise ValueError(f"path que no empieza por M: {d[:40]}")
    for order, body in orders:
        size = ARGUMENTS.get(order.upper())
        numbers = re.findall(NUMBER, body)
        rest = re.sub(NUMBER, "", body).strip(" ,\n\t")
        if size is None or re.sub(r"[\s,]", "", rest):
            raise ValueError(f"path no admitido en «{order}{body.strip()[:30]}»")
        if (len(numbers) % size or not numbers) if size else numbers:
            raise ValueError(f"path con números de más o de menos en «{order}{body.strip()[:30]}»")


def path_of(tag, a):
    if tag == "path":
        check_path(a["d"])
        return re.sub(r"\s+", " ", a["d"]).strip()
    if tag == "circle":
        x, y, r = (float(a[k]) for k in ("cx", "cy", "r"))
        return f"M{x - r:g},{y:g}a{r:g},{r:g} 0 1 0 {2 * r:g},0a{r:g},{r:g} 0 1 0 {-2 * r:g},0Z"
    x, y, w, h = (float(a.get(k, 0)) for k in ("x", "y", "width", "height"))
    r = min(float(a.get("rx", 0)), w / 2, h / 2)
    if r == 0:
        return f"M{x:g},{y:g}h{w:g}v{h:g}h{-w:g}Z"
    arc = lambda dx, dy: f"a{r:g},{r:g} 0 0 1 {dx:g},{dy:g}"
    return (f"M{x + r:g},{y:g}h{w - 2 * r:g}{arc(r, r)}v{h - 2 * r:g}{arc(-r, r)}"
            f"h{2 * r - w:g}{arc(-r, -r)}v{2 * r - h:g}{arc(r, -r)}Z")


def color(value, opacity):
    if value == "none":
        return "null"
    if not re.fullmatch(r"#[0-9A-Fa-f]{6}", value):
        raise ValueError(f"color no admitido: {value}")
    return f"Color(0x{round(float(opacity) * 255):02X}{value[1:].upper()})"


def shapes(element, style):
    tag = element.tag.split("}")[-1]
    if tag not in GEOMETRY:
        raise ValueError(f"<{tag}> no admitido")
    unknown = set(element.attrib) - GEOMETRY[tag] - set(INHERITED) - {"id", "display"}
    if unknown or ("display" in element.attrib and element.get("id") != "nieve"):
        raise ValueError(f"<{tag}>: atributos no admitidos {sorted(unknown) or ['display']}")
    style = {**style, **{k: v for k, v in element.attrib.items() if k in INHERITED}}
    if tag == "g":
        return [shape for child in element for shape in shapes(child, style)]
    stroked = style["stroke"] != "none"
    args = [f'"{path_of(tag, element.attrib)}"', color(style["fill"], style["fill-opacity"])]
    if stroked:
        args += [color(style["stroke"], style["stroke-opacity"]), f'{number(style["stroke-width"])}f']
    return [f"ArtShape({', '.join(args)})"]


def corners(shape):
    """Los puntos por los que pasa una forma; de las curvas, solo sus extremos."""
    if shape.tag.endswith("rect"):
        x, y, w, h = (float(shape.get(k, 0)) for k in ("x", "y", "width", "height"))
        return [(x, y), (x + w, y), (x + w, y + h), (x, y + h)]
    points, x, y = [], 0.0, 0.0
    for command, body in re.findall(r"([A-Za-z])([^A-Za-z]*)", shape.get("d", "")):
        n = [float(v) for v in re.findall(r"-?\d*\.?\d+", body)]
        size = {"H": 1, "V": 1, "A": 7, "C": 6, "Q": 4, "S": 4, "T": 2, "M": 2, "L": 2}.get(command.upper())
        for i in range(0, len(n), size or 1):
            step, relative = n[i:i + size], command.islower()
            if command.upper() == "H":
                x = step[0] + (x if relative else 0)
            elif command.upper() == "V":
                y = step[0] + (y if relative else 0)
            else:
                x, y = step[-2] + (x if relative else 0), step[-1] + (y if relative else 0)
            points.append((x, y))
    return points


def filled(element, color, fill=None):
    """Los puntos de cada forma de ese color."""
    fill = element.get("fill", fill)
    if len(element):
        return [found for child in element for found in filled(child, color, fill)]
    return [corners(element)] if fill == color else []


def extent(shape):
    if shape.tag.endswith("circle"):
        x, y, r = (float(shape.get(k)) for k in ("cx", "cy", "r"))
        return [(x - r, y - r), (x + r, y + r)]
    return corners(shape)


def door(details, ground):
    """Centro y ancho de la puerta: lo de color puerta que se apoya en el suelo."""
    for points in filled(details, DOOR):
        xs = [p[0] for p in points]
        if abs(max(p[1] for p in points) - ground) < 1:
            return (min(xs) + max(xs)) / 2, max(xs) - min(xs)
    raise ValueError(f"no hay una puerta {DOOR} apoyada en el suelo")


def eaves(roof):
    """Dónde cuelgan los carámbanos: el borde de abajo del tejado, cada 42 px."""
    points = corners(roof)
    left, right = min(p[0] for p in points) + 5, max(p[0] for p in points) - 5
    count = max(1, int((right - left) / 42))
    hanging = []
    for i in range(count):
        at = left + (right - left) * (i + 0.5) / count
        crossed = [y0 + (y1 - y0) * (at - x0) / (x1 - x0)
                   for (x0, y0), (x1, y1) in zip(points, points[1:] + points[:1])
                   if x0 != x1 and min(x0, x1) <= at <= max(x0, x1)]
        hanging.append(f"Offset({at:.0f}f, {max(crossed):.0f}f)")
    return ", ".join(hanging)


def read(file):
    svg = ET.parse(file).getroot()
    unknown = set(svg.attrib) - {"width", "height", "viewBox", "data-humo", "data-antena"}
    if unknown:
        raise ValueError(f"<svg>: atributos no admitidos {sorted(unknown)}")
    x, y, width, height = map(float, svg.get("viewBox").split())
    if (x, y) != (0, 0):
        raise ValueError("el viewBox tiene que empezar en 0 0")
    return svg, width, height, [layer.get("id") for layer in svg]


def convert_decor(file):
    """Un adorno: se apoya en el borde inferior y lleva `dibujo` y, si acaso, `luz` y `nieve`."""
    svg, width, height, found = read(file)
    layers = ["dibujo", "luz", "nieve"]
    if found[:1] != ["dibujo"] or found != [layer for layer in layers if layer in found]:
        raise ValueError(f"capas {found}; tienen que ser dibujo y, en este orden, luz y nieve si las hay")
    street = not file.stem.startswith(("v-", "b-"))
    if street != ("nieve" in found):
        raise ValueError("la capa nieve va en los adornos de calle, y solo en ellos")
    lines = [f"internal val {file.stem.upper().replace('-', '_')} by lazy {{", "    SceneDecor(",
             f"        width = {width:g}f,", f"        height = {height:g}f,"]
    if any(not shapes(layer, INHERITED) for layer in svg):
        raise ValueError("hay una capa vacía")
    solid = [point for shape in svg[0].iter() if not len(shape) for point in extent(shape)]
    left, right = min(x for x, _ in solid), max(x for x, _ in solid)
    if left < DECOR_MARGIN - 1 or right > width - DECOR_MARGIN + 1:
        raise ValueError(f"tiene que dejar {DECOR_MARGIN} px libres a cada lado: va de {left:g} a {right:g} de {width:g}")
    for layer, field in (("dibujo", "drawing"), ("luz", "glow"), ("nieve", "snow")):
        if layer in found:
            lines += [f"        {field} = listOf(",
                      *(f"            {s}," for s in shapes(svg[found.index(layer)], INHERITED)), "        ),"]
    return "\n".join(lines + ["    )", "}"])


def convert(file):
    # Con `lazy` cada edificio se crea en su propio método: todos juntos pasarían de
    # los 64 KB que admite la JVM para uno.
    svg, width, height, found = read(file)
    if found != LAYERS:
        raise ValueError(f"capas {found}; tienen que ser {LAYERS}")
    name = file.stem.upper().replace("-", "_")
    lines = [f"internal val {name} by lazy {{", f"    SceneArt(", f"        centerX = {width / 2:g}f,",
             f"        groundY = {height - GROUND_PX:g}f,"]
    lines.append(f"        eaves = listOf({eaves(svg[LAYERS.index('tejado')][0])}),")
    details, ground = svg[LAYERS.index("detalles")], height - GROUND_PX
    center, wide = door(details, ground)
    low = any(max(y for _, y in points) > ground - 100 for points in filled(details, PLANTER))
    lines += [f"        doorX = {center:g}f,", f"        doorWidth = {wide:g}f,",
              f"        lowPlanters = {str(low).lower()},"]
    for attribute, field in (("data-humo", "chimney"), ("data-antena", "antenna")):
        if attribute in svg.attrib:
            at_x, at_y = map(float, svg.get(attribute).split(","))
            lines.append(f"        {field} = Offset({at_x:g}f, {at_y:g}f),")
    names = ["wall", "shade", "roof", "details", "outline", "windows", "snow"]
    for layer, field in zip(svg, names):
        lines += [f"        {field} = listOf(", *(f"            {s}," for s in shapes(layer, INHERITED)), "        ),"]
    return "\n".join(lines + ["    )", "}"])


def convert_all(files):
    """Convierte cada fichero; si alguno falla, los dice todos y sale."""
    blocks, failed = [], False
    for file in files:
        try:
            blocks.append((convert_decor if file.resolve().parent.name in ("adornos", "huecos") else convert)(file))
        except (ValueError, KeyError, AttributeError, OSError, ET.ParseError) as error:
            print(f"{file.name}: {error!r}", file=sys.stderr)
            failed = True
    if failed:
        sys.exit(1)
    return blocks


def write(target, blocks, imports):
    target.write_text(
        "package com.nubo.nubo.ui.scene\n\n" + "".join(f"import {name}\n" for name in imports)
        + "\n// Generado por tools/svg-edificios.py desde assets/edificios: no lo edites a mano.\n\n"
        + "\n\n".join(blocks) + "\n", encoding="utf-8")
    print(f"{len(blocks)} dibujos en {target.relative_to(ROOT)}")


def main():
    if sys.argv[1:2] == ["--check"]:
        print(f"{len(convert_all([Path(name) for name in sys.argv[2:]]))} bien")
        return
    color = "androidx.compose.ui.graphics.Color"
    # Antes de escribir nada, para no dejar unos ficheros nuevos y otros viejos.
    families = {}
    for file in sorted(SOURCE.glob("*.svg")):
        families.setdefault(REGIONS.get(file.stem.split("-")[0], ""), []).append(file)
    buildings = {TARGET.with_name(f"SceneArtData{name}.kt"): convert_all(files) for name, files in families.items()}
    decor, gaps = (convert_all(sorted(source.glob("*.svg"))) for source in (DECOR_SOURCE, GAP_SOURCE))
    for target, blocks in buildings.items():
        write(target, blocks, ["androidx.compose.ui.geometry.Offset", color])
    write(DECOR_TARGET, decor, [color])
    write(GAP_TARGET, gaps, [color])


if __name__ == "__main__":
    main()
