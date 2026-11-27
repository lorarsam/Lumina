"""Genera una clave efímera para los escenarios de prueba; no imprime la clave."""
import argparse
import re
import secrets
from pathlib import Path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--avd", required=True, help="ID del primer AVD, tal como figura en emulator -list-avds")
    parser.add_argument("--segundo-avd", help="ID de un AVD distinto para repetir la prueba")
    parser.add_argument("--adc", type=int, choices=range(4096), metavar="0..4095", help="Simula un ADC fijo exclusivamente en la demo")
    args = parser.parse_args()
    avds = [avd for avd in (args.avd, args.segundo_avd) if avd is not None]
    if len(avds) != len(set(avds)) or any(not re.fullmatch(r"[a-zA-Z0-9_.-]+", avd) for avd in avds):
        parser.error("Usa identificadores de AVD válidos y distintos")

    firmware = Path(__file__).resolve().parent
    targets = [firmware / "nodo_a" / "lumina_local.h", firmware / "eva2.local.yaml"]
    if args.segundo_avd:
        targets.append(firmware / "eva2.second.local.yaml")
    if any(path.exists() for path in targets):
        parser.error("Ya existe una configuración local; no se sobrescribirá")
    key = secrets.token_hex(32)
    template = (firmware / "eva2.yaml").read_text(encoding="utf-8")
    header = (firmware / "nodo_a" / "lumina_local.h.example").read_text(encoding="utf-8")
    header = header.replace('LUMINA_HMAC_KEY_HEX ""', f'LUMINA_HMAC_KEY_HEX "{key}"', 1)
    if args.adc is not None:
        header += f"\n#define LUMINA_HZB_SIM_ADC {args.adc}\n"
    with targets[0].open("x", encoding="utf-8") as out:
        out.write(header)
    for path, avd in zip(targets[1:], avds):
        scenario = re.sub(r"(?m)^(\s+avd:) .+$", rf'\1 "{avd}"', template)
        scenario = scenario.replace('        hzb_test: "1"', f'        hzb_test: "1"\n        hzb_key_hex: "{key}"', 1)
        with path.open("x", encoding="utf-8") as out:
            out.write(scenario)
    print("Configuración local creada. Ejecuta eva2.local.yaml (y eva2.second.local.yaml si corresponde).")


if __name__ == "__main__":
    main()
