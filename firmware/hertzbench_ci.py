"""Run EVA2 with disposable configuration and export only redacted text diagnostics."""

import argparse
import ipaddress
import os
import re
import secrets
import shutil
import subprocess
import tempfile
from pathlib import Path
from urllib.parse import urlsplit

import yaml


FIRMWARE = Path(__file__).resolve().parent
LOGS = ("resultado.txt", "serial-*.log", "worker-*.stderr.log", "*-emulator.log", "metrics.json")
HEX_256 = re.compile(r"[0-9a-f]{64}", re.IGNORECASE)
REDES = tuple(ipaddress.ip_network(red) for red in ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "169.254.0.0/16"))


def nodo_android(scenario):
    (phone,) = (node["android"] for node in scenario["nodes"] if node["board"] == "android")
    return phone


def escenario_snapshot(origen, destino):
    origen = origen.resolve()
    escenario = yaml.safe_load(origen.read_text(encoding="utf-8"))
    for nodo in escenario["nodes"]:
        if isinstance(nodo.get("firmware"), str):
            nodo["firmware"] = str((origen.parent / nodo["firmware"]).resolve())
    phone = nodo_android(escenario)
    phone["apk"] = str((origen.parent / phone["apk"]).resolve())
    phone["snapshot"] = True
    destino.write_text(yaml.safe_dump(escenario, sort_keys=False, allow_unicode=True), encoding="utf-8")


def nombre_avd(value):
    if not re.fullmatch(r"[a-zA-Z0-9_.-]+", value) or value in (".", ".."):
        raise argparse.ArgumentTypeError("Nombre de AVD no válido")
    return value


def url_local(value):
    try:
        parts = urlsplit(value)
        ip = ipaddress.IPv4Address(parts.hostname or "")
        port = parts.port
        if (
            parts.scheme != "http" or not any(ip in red for red in REDES)
            or parts.username is not None or parts.path not in ("", "/")
            or port == 0 or "?" in value or "#" in value
            or parts.netloc != str(ip) + (f":{port}" if port is not None else "")
        ):
            raise ValueError
    except ValueError as exc:
        raise argparse.ArgumentTypeError("Indica una URL HTTP de IPv4 local, con puerto opcional") from exc
    return value


def crear_avd(imagen, avd, dispositivo):
    android_home = Path(os.environ.get("ANDROID_USER_HOME") or Path.home() / ".android")
    avd_home = Path(os.environ.get("ANDROID_AVD_HOME") or android_home / "avd").resolve()
    avd_home.mkdir(parents=True, exist_ok=True)
    ruta = avd_home / f"{avd}.avd"
    subprocess.run(
        ["avdmanager", "create", "avd", "--name", avd, "--package", imagen, "--device", dispositivo, "--path", str(ruta)],
        input="no\n", text=True, check=True,
    )
    config = ruta / "config.ini"
    texto = config.read_text(encoding="utf-8")
    lineas = [line for line in texto.splitlines() if line.split("=", 1)[0] != "hw.ramSize"]
    config.write_text("\n".join([*lineas, "hw.ramSize=2048", ""]), encoding="utf-8")


def perfiles_avd(primero, segundo):
    listado = subprocess.check_output(["avdmanager", "list", "device"], text=True)
    ids = re.findall(r'^id:\s*\d+\s+or\s+"([^"\r\n]+)"', listado, re.MULTILINE)
    telefonos = [identificador for identificador in ids if re.fullmatch(r"pixel(?:_[0-9]+[a-z]*)?(?:_xl|_pro)?", identificador)]
    preferencias = dict.fromkeys([*(p for p in (primero, segundo) if p in telefonos), *reversed(telefonos)])
    if len(preferencias) < 2:
        raise ValueError("avdmanager no ofrece dos perfiles de teléfono Pixel")
    return list(preferencias)[:2]


def preparar(temporal, avd, url, adc, snapshot=False):
    escenario = yaml.safe_load((FIRMWARE / "eva2.yaml").read_text(encoding="utf-8"))
    (nodo,) = (node for node in escenario["nodes"] if node["board"] == "esp32")
    sketch = (FIRMWARE / nodo["firmware"]).resolve()
    copia = temporal / sketch.name
    copia.mkdir()
    for archivo in sketch.iterdir():
        if archivo.suffix in (".ino", ".h", ".hpp", ".c", ".cpp") and archivo.name != "lumina_local.h" and archivo.is_file():
            shutil.copyfile(archivo, copia / archivo.name)

    clave = secrets.token_hex(32)
    header = (sketch / "lumina_local.h.example").read_text(encoding="utf-8")
    header, reemplazos = re.subn(r'(?m)^#define LUMINA_HMAC_KEY_HEX ""$', f'#define LUMINA_HMAC_KEY_HEX "{clave}"', header)
    if reemplazos != 1:
        raise ValueError("No se encontró la clave vacía en la plantilla del firmware")
    if adc is not None:
        header += f"\n#define LUMINA_HZB_SIM_ADC {adc}\n"
    (copia / "lumina_local.h").write_text(header, encoding="utf-8")

    nodo["firmware"] = str(copia)
    phone = nodo_android(escenario)
    phone["avd"] = avd
    phone["apk"] = str((FIRMWARE / phone["apk"]).resolve())
    if snapshot:
        phone["snapshot"] = True
    phone["extras"]["board_url"] = url or url_local(phone["extras"]["board_url"])
    phone["extras"]["hzb_key_hex"] = clave
    config = temporal / "eva2.yaml"
    config.write_text(yaml.safe_dump(escenario, sort_keys=False, allow_unicode=True), encoding="utf-8")
    return config, clave


def guardar_evidencia(raw, destino, clave):
    destino.mkdir(parents=True, exist_ok=True)
    for patron in LOGS:
        for path in raw.glob(patron):
            if path.is_file():
                texto = path.read_text(encoding="utf-8", errors="replace")
                texto = HEX_256.sub("[hex omitido]", texto.replace(clave, "[clave omitida]"))
                (destino / path.name).write_text(texto, encoding="utf-8")


def correr(args):
    url = url_local(args.url) if args.url else None
    adc = int(args.adc) if args.adc else None
    if adc is not None and not 0 <= adc <= 4095:
        raise ValueError("ADC fuera de rango: usa 0–4095 o deja el campo vacío")
    with tempfile.TemporaryDirectory(prefix="lumina-eva2-") as tmp:
        temporal = Path(tmp)
        config, clave = preparar(temporal, args.avd, url, adc, snapshot=args.snapshot)
        raw = temporal / "resultados"
        raw.mkdir()
        informe = raw / "resultado.txt"
        comando = ["deno", "task", "hertzbench"]
        try:
            with informe.open("w", encoding="utf-8") as stream:
                for command in (["validate", str(config)], ["run", str(config), "--out", str(raw)]):
                    status = subprocess.run([*comando, *command], cwd=args.hertzbench, stdout=stream, stderr=subprocess.STDOUT)
                    if status.returncode != 0:
                        break
        finally:
            guardar_evidencia(raw, args.evidencia, clave)
        texto = (args.evidencia / informe.name).read_text(encoding="utf-8")
        if status.returncode == 0 and "RESULT: PASS" in texto.splitlines():
            print(f"{args.avd}: RESULT: PASS")
            return 0
        print(f"{args.avd}: no obtuvo RESULT: PASS. Revisa resultado.txt en los artefactos.")
        return 1


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="comando", required=True)
    avd = sub.add_parser("avd")
    avd.add_argument("escenario", type=Path)
    snapshot = sub.add_parser("escenario-snapshot")
    snapshot.add_argument("origen", type=Path)
    snapshot.add_argument("destino", type=Path)
    perfiles = sub.add_parser("perfiles")
    perfiles.add_argument("primero")
    perfiles.add_argument("segundo")
    crear = sub.add_parser("crear-avd")
    crear.add_argument("imagen")
    crear.add_argument("avd", type=nombre_avd)
    crear.add_argument("dispositivo", type=nombre_avd)
    lumina = sub.add_parser("lumina")
    lumina.add_argument("--avd", required=True, type=nombre_avd)
    lumina.add_argument("--url", default="")
    lumina.add_argument("--adc", default="")
    lumina.add_argument("--snapshot", action="store_true")
    lumina.add_argument("--hertzbench", required=True, type=Path)
    lumina.add_argument("--evidencia", required=True, type=Path)
    args = parser.parse_args()
    if args.comando == "avd":
        print(nombre_avd(nodo_android(yaml.safe_load(args.escenario.read_text(encoding="utf-8")))["avd"]))
        return 0
    if args.comando == "escenario-snapshot":
        escenario_snapshot(args.origen, args.destino)
        return 0
    if args.comando == "perfiles":
        print(*perfiles_avd(args.primero, args.segundo))
        return 0
    if args.comando == "crear-avd":
        crear_avd(args.imagen, args.avd, args.dispositivo)
        return 0
    try:
        return correr(args)
    except (argparse.ArgumentTypeError, ValueError) as exc:
        parser.error(str(exc))


if __name__ == "__main__":
    raise SystemExit(main())
