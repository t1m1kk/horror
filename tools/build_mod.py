#!/usr/bin/env python3
"""Сборка The Presence Bridge без ForgeGradle.

Скрипт рассчитан на CI (GitHub Actions) или любой ПК с JDK 17 и доступом в сеть.
Он скачивает Minecraft 1.20.1 и Forge 47.x, компилирует mod/src/*.java против
обфусцированных (SRG) имён — ровно так, как мод собирался изначально, — и пакует jar.

Использование:
    python tools/build_mod.py [--out build] [--version 0.9.1]

Переменные окружения:
    MC_VERSION, FORGE_VERSION, JAVA_HOME (необязательно), PRESENCE_VERSION
"""
from __future__ import annotations

import argparse
import json
import os
import shutil
import subprocess
import sys
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MOD = ROOT / "mod"
CACHE = ROOT / ".cache" / "mod-build"
MAVEN_FORGE = "https://maven.minecraftforge.net"
UA = {"User-Agent": "presence-bridge-build/1.0"}

MC_VERSION = os.environ.get("MC_VERSION", "1.20.1")
FORGE_VERSION = os.environ.get("FORGE_VERSION", "1.20.1-47.2.0")

# Артефакты Forge, которые нужны только на этапе компиляции (аннотации, event bus, FML).
FORGE_ARTIFACTS = [
    ("net/minecraftforge/forge/{v}/forge-{v}-universal.jar", {"v": FORGE_VERSION}),
    ("net/minecraftforge/eventbus/6.0.5/eventbus-6.0.5.jar", {}),
    ("net/minecraftforge/fmlcore/{f}/fmlcore-{f}.jar", {"f": FORGE_VERSION}),
    ("net/minecraftforge/fmlloader/{f}/fmlloader-{f}.jar", {"f": FORGE_VERSION}),
    ("net/minecraftforge/javafmllanguage/{f}/javafmllanguage-{f}.jar", {"f": FORGE_VERSION}),
    ("net/minecraftforge/lowcodelanguage/{f}/lowcodelanguage-{f}.jar", {"f": FORGE_VERSION}),
    ("net/minecraftforge/mclanguage/{f}/mclanguage-{f}.jar", {"f": FORGE_VERSION}),
    ("net/minecraftforge/forgespi/7.0.1/forgespi-7.0.1.jar", {}),
    ("net/minecraftforge/coremods/5.2.4/coremods-5.2.4.jar", {}),
]


def log(*parts: object) -> None:
    print(*parts, flush=True)


def download(url: str, target: Path) -> Path:
    if target.is_file() and target.stat().st_size > 0:
        return target
    target.parent.mkdir(parents=True, exist_ok=True)
    log("  get", url)
    tmp = target.with_suffix(target.suffix + ".part")
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=120) as response, open(tmp, "wb") as handle:
        shutil.copyfileobj(response, handle)
    tmp.replace(target)
    return target


def minecraft_jar() -> tuple[Path, list[Path]]:
    """Возвращает (client.jar, [library jars]) для нужной версии Minecraft."""
    folder = CACHE / "minecraft" / MC_VERSION
    manifest_path = folder / "version_manifest_v2.json"
    download("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json", manifest_path)
    manifest = json.loads(manifest_path.read_text("utf8"))
    entry = next((v for v in manifest["versions"] if v["id"] == MC_VERSION), None)
    if entry is None:
        raise SystemExit(f"Minecraft {MC_VERSION} не найден в манифесте")

    version_json = folder / "version.json"
    download(entry["url"], version_json)
    version = json.loads(version_json.read_text("utf8"))

    client = download(version["downloads"]["client"]["url"], folder / "client.jar")

    libraries: list[Path] = []
    for library in version["libraries"]:
        artifact = library.get("downloads", {}).get("artifact")
        if not artifact:
            continue  # нативы не нужны для компиляции
        name = Path(artifact["path"]).name
        libraries.append(download(artifact["url"], folder / "libs" / name))
    return client, libraries


def forge_jars() -> list[Path]:
    folder = CACHE / "forge" / FORGE_VERSION
    jars: list[Path] = []
    for template, values in FORGE_ARTIFACTS:
        path = template.format(**values)
        name = Path(path).name
        target = folder / name
        try:
            jars.append(download(f"{MAVEN_FORGE}/{path}", target))
        except Exception as error:  # необязательные артефакты просто пропускаем
            log("  skip", name, type(error).__name__)
    if not jars:
        raise SystemExit("Не удалось скачать ни одного артефакта Forge")
    return jars


def javac() -> str:
    home = os.environ.get("JAVA_HOME")
    if home:
        candidate = Path(home) / "bin" / ("javac.exe" if os.name == "nt" else "javac")
        if candidate.is_file():
            return str(candidate)
    found = shutil.which("javac")
    if not found:
        raise SystemExit("javac не найден: установите JDK 17 и задайте JAVA_HOME")
    return found


def compile_sources(classpath: list[Path], out: Path) -> None:
    sources = sorted((MOD / "src").glob("*.java"))
    if not sources:
        raise SystemExit("В mod/src нет исходников")
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    separator = ";" if os.name == "nt" else ":"
    command = [
        javac(),
        "-proc:none",
        "-encoding", "UTF-8",
        "-nowarn",
        "-d", str(out),
        "-cp", separator.join(str(path) for path in classpath),
        *[str(source) for source in sources],
    ]
    log("javac:", len(sources), "файлов")
    result = subprocess.run(command)
    if result.returncode != 0:
        raise SystemExit("Компиляция не удалась")


def read_version(override: str | None) -> str:
    if override:
        return override
    env = os.environ.get("PRESENCE_VERSION")
    if env:
        return env
    return (MOD / "version.txt").read_text("utf8").strip()


def pack(classes: Path, version: str, output: Path) -> None:
    mandatory = [MOD / "pack.mcmeta", MOD / "META-INF" / "mods.toml", MOD / "META-INF" / "MANIFEST.MF"]
    for path in mandatory:
        if not path.is_file():
            raise SystemExit(f"Нет обязательного файла {path}")

    output.parent.mkdir(parents=True, exist_ok=True)
    if output.exists():
        output.unlink()

    with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as jar:
        jar.write(MOD / "META-INF" / "MANIFEST.MF", "META-INF/MANIFEST.MF")
        jar.writestr("META-INF/mods.toml", (MOD / "META-INF" / "mods.toml")
                     .read_text("utf8").replace('version="0.0.0"', f'version="{version}"'))
        jar.write(MOD / "pack.mcmeta", "pack.mcmeta")

        for path in sorted((MOD / "assets").rglob("*")):
            if path.is_file():
                jar.write(path, "assets/" + path.relative_to(MOD / "assets").as_posix())

        class_files = sorted(classes.rglob("*.class"))
        if not class_files:
            raise SystemExit("Нет скомпилированных классов")
        for path in class_files:
            jar.write(path, path.relative_to(classes).as_posix())

    with zipfile.ZipFile(output) as jar:
        broken = jar.testzip()
        if broken:
            raise SystemExit(f"Повреждённый файл в jar: {broken}")
        names = jar.namelist()
        if len(names) != len(set(names)):
            raise SystemExit("Дубликаты в jar")
        toml = jar.read("META-INF/mods.toml").decode("utf8")
        if f'version="{version}"' not in toml:
            raise SystemExit("Версия не попала в mods.toml")
        if jar.read("pack.mcmeta").decode("utf8").count("pack_format") != 1:
            raise SystemExit("Некорректный pack.mcmeta")
        sounds = json.loads(jar.read("assets/presence_bridge/sounds.json"))
        for name in sounds:
            if jar.read(f"assets/presence_bridge/sounds/{name}.ogg")[:4] != b"OggS":
                raise SystemExit(f"Битый звук {name}")
        log("jar:", output.name, len(names), "файлов,", len(sounds), "звуков")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default="build")
    parser.add_argument("--version")
    options = parser.parse_args()

    log("Minecraft", MC_VERSION, "+ Forge", FORGE_VERSION)
    client, libraries = minecraft_jar()
    forge = forge_jars()
    log("classpath:", 1 + len(libraries), "библиотек +", len(forge), "Forge")

    classes = Path(options.out) / "classes"
    compile_sources([client, *libraries, *forge], classes)

    version = read_version(options.version)
    log("version", version)
    pack(classes, version, Path(options.out) / f"Presence-Bridge-{version}.jar")
    log("Готово")


if __name__ == "__main__":
    sys.exit(main())
