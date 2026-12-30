#!/usr/bin/env python3
"""Показывает SRG-имена членов Minecraft по официальным именам.

Мод написан на официальных именах классов и SRG-именах методов/полей
(например, Minecraft.getInstance -> m_91087_). Чтобы не угадывать SRG-имя,
этот скрипт объединяет официальные маппинги Mojang и MCPConfig.

Использование (в CI, где уже скачаны маппинги из tools/build_mod.py):
    python tools/find_srg.py tools/probe.txt

Формат probe.txt:
    C net.minecraft.world.entity.item.ItemEntity     # просто отметить класс
    M net.minecraft.world.item.Items ITEM_PICKUP      # поле по официальному имени
    F net.minecraft.world.entity.Entity setDeltaMovement
    J net.minecraft.world.entity.item.ItemEntity      # javap класса из remapped jar
"""
from __future__ import annotations

import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE = ROOT / ".cache" / "mod-build"
MC_VERSION = "1.20.1"


def load_mappings() -> tuple[dict[str, str], dict[str, str], dict[str, str]]:
    """official class -> obf, official member -> obf, (owner,name,desc) obf -> srg."""
    client_txt = CACHE / "minecraft" / MC_VERSION / "client.txt"
    tsv = CACHE / f"mappings-{MC_VERSION}.tsv"
    if not client_txt.is_file() or not tsv.is_file():
        raise SystemExit("Нет маппингов: сначала запустите tools/build_mod.py")

    srg: dict[str, str] = {}
    for line in tsv.read_text("utf8").splitlines():
        parts = line.split("\t")
        if parts[0] == "M":
            srg[f"{parts[1]}#{parts[2]}{parts[3]}"] = parts[4]
        elif parts[0] == "F":
            srg[f"{parts[1]}#{parts[2]}"] = parts[3]
        elif parts[0] == "C":
            srg[f"class#{parts[2]}"] = parts[1]

    official_class: dict[str, str] = {}
    official_member: dict[str, str] = {}
    current_obf = None
    class_re = re.compile(r"^(\S+) -> (\S+):$")
    method_re = re.compile(r"^\s+.*?(\S+)\((.*?)\) -> (\S+)$")
    field_re = re.compile(r"^\s+\S+ (\S+) -> (\S+)$")
    for line in client_txt.read_text("utf8", errors="replace").splitlines():
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        match = class_re.match(line)
        if match:
            official, obf = match.group(1), match.group(2)
            current_obf = obf.replace(".", "/")
            official_class[official] = current_obf
            continue
        match = method_re.match(line)
        if match and current_obf:
            name, args, obf = match.group(1), match.group(2), match.group(3)
            official_member[f"{current_obf}#{name}"] = obf
            continue
        match = field_re.match(line)
        if match and current_obf:
            name, obf = match.group(1), match.group(2)
            official_member[f"{current_obf}#{name}"] = obf
    return official_class, official_member, srg


def javap(java: str, jar: Path, class_name: str) -> None:
    tool = Path(java).with_name("javap" + (".exe" if java.endswith(".exe") else ""))
    result = subprocess.run([str(tool), "-p", "-cp", str(jar), class_name],
                            capture_output=True, text=True)
    print(result.stdout or result.stderr)


def main() -> None:
    probe = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("tools/probe.txt")
    if not probe.is_file():
        print("probe-файл не найден:", probe)
        return
    official_class, official_member, srg = load_mappings()
    jar = next(iter(sorted((CACHE / "minecraft").glob("client-*-official-srg-*.jar"))), None)
    java = shutil.which("java") or "java"

    for raw in probe.read_text("utf8").splitlines():
        line = raw.split("#")[0].strip()
        if not line:
            continue
        parts = line.split()
        kind = parts[0].upper()
        if kind == "J" and jar:
            print(f"\n=== javap {parts[1]}")
            javap(java, jar, parts[1])
            continue
        owner = parts[1]
        obf_owner = official_class.get(owner)
        if not obf_owner:
            print(f"{owner}: нет в официальных маппингах")
            continue
        if kind == "C":
            print(f"{owner} -> obf {obf_owner}")
            continue
        name = parts[2]
        obf_name = official_member.get(f"{obf_owner}#{name}")
        if not obf_name:
            print(f"{owner}#{name}: нет в маппингах")
            continue
        if kind == "F":
            print(f"{owner}#{name} -> {srg.get(f'{obf_owner}#{obf_name}', '?')}")
        else:
            found = sorted(f"{value}{key[len(obf_owner)+len(obf_name)+1:]}"
                           for key, value in srg.items()
                           if key.startswith(f"{obf_owner}#{obf_name}("))
            if len(found) == 1:
                print(f"{owner}#{name} -> {found[0]}")
            else:
                print(f"{owner}#{name} ->")
                for item in found:
                    print(f"    {item}")


if __name__ == "__main__":
    main()
