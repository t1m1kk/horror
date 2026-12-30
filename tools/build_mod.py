#!/usr/bin/env python3
"""Сборка The Presence Bridge без ForgeGradle.

Что делает скрипт:
  1. скачивает Minecraft 1.20.1 (client.jar, библиотеки) и Forge 47.x;
  2. переименовывает классы Minecraft в официальные имена, а методы/поля — в SRG
     (ровно та схема имён, в которой написан мод и в которой работает Forge);
  3. компилирует mod/src/*.java обычным javac;
  4. собирает jar с ресурсами из mod/assets.

Запуск:  python tools/build_mod.py [--out build] [--version 0.9.1]
Нужен JDK 17 (JAVA_HOME или javac в PATH) и доступ в интернет.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MOD = ROOT / "mod"
CACHE = ROOT / ".cache" / "mod-build"
FORGE_MAVEN = "https://maven.minecraftforge.net"
CENTRAL = "https://repo1.maven.org/maven2"
MCPCONFIG = ("https://raw.githubusercontent.com/MinecraftForge/MCPConfig/master/"
             "versions/release/1.20.1/joined.tsrg")
UA = {"User-Agent": "presence-bridge-build/1.0"}

MC_VERSION = os.environ.get("MC_VERSION", "1.20.1")
FORGE_VERSION = os.environ.get("FORGE_VERSION", "1.20.1-47.2.0")

FORGE_ARTIFACTS = [
    f"net/minecraftforge/forge/{FORGE_VERSION}/forge-{FORGE_VERSION}-universal.jar",
    "net/minecraftforge/eventbus/6.0.5/eventbus-6.0.5.jar",
    f"net/minecraftforge/fmlcore/{FORGE_VERSION}/fmlcore-{FORGE_VERSION}.jar",
    f"net/minecraftforge/fmlloader/{FORGE_VERSION}/fmlloader-{FORGE_VERSION}.jar",
    f"net/minecraftforge/javafmllanguage/{FORGE_VERSION}/javafmllanguage-{FORGE_VERSION}.jar",
    f"net/minecraftforge/lowcodelanguage/{FORGE_VERSION}/lowcodelanguage-{FORGE_VERSION}.jar",
    f"net/minecraftforge/mclanguage/{FORGE_VERSION}/mclanguage-{FORGE_VERSION}.jar",
    "net/minecraftforge/forgespi/7.0.1/forgespi-7.0.1.jar",
    "net/minecraftforge/coremods/5.2.4/coremods-5.2.4.jar",
]

ASM_ARTIFACTS = [
    "org/ow2/asm/asm/9.6/asm-9.6.jar",
    "org/ow2/asm/asm-commons/9.6/asm-commons-9.6.jar",
    "org/ow2/asm/asm-tree/9.6/asm-tree-9.6.jar",
    "org/ow2/asm/asm-analysis/9.6/asm-analysis-9.6.jar",
]


def log(*parts: object) -> None:
    print(*parts, flush=True)


def download(url: str, target: Path) -> Path:
    if target.is_file() and target.stat().st_size > 0:
        return target
    target.parent.mkdir(parents=True, exist_ok=True)
    log("  get", url)
    tmp = target.with_name(target.name + ".part")
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=180) as response, open(tmp, "wb") as handle:
        shutil.copyfileobj(response, handle)
    tmp.replace(target)
    return target


def minecraft() -> tuple[Path, list[Path], Path]:
    """client.jar, библиотеки и официальные маппинги Mojang."""
    folder = CACHE / "minecraft" / MC_VERSION
    manifest = download("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json",
                        folder / "version_manifest_v2.json")
    versions = json.loads(manifest.read_text("utf8"))["versions"]
    entry = next((v for v in versions if v["id"] == MC_VERSION), None)
    if entry is None:
        raise SystemExit(f"Minecraft {MC_VERSION} не найден в манифесте")

    version_path = download(entry["url"], folder / "version.json")
    version = json.loads(version_path.read_text("utf8"))
    client = download(version["downloads"]["client"]["url"], folder / "client.jar")
    mappings = download(version["downloads"]["client_mappings"]["url"], folder / "client.txt")

    libraries: list[Path] = []
    for library in version["libraries"]:
        artifact = library.get("downloads", {}).get("artifact")
        if not artifact:
            continue  # нативы для компиляции не нужны
        libraries.append(download(artifact["url"], folder / "libs" / Path(artifact["path"]).name))
    return client, libraries, mappings


def forge_and_asm() -> list[Path]:
    jars: list[Path] = []
    for path in FORGE_ARTIFACTS:
        try:
            jars.append(download(f"{FORGE_MAVEN}/{path}", CACHE / "forge" / Path(path).name))
        except Exception as error:
            log("  skip", Path(path).name, type(error).__name__)
    for path in ASM_ARTIFACTS:
        jars.append(download(f"{CENTRAL}/{path}", CACHE / "asm" / Path(path).name))
    if not any(jar.name.startswith("forge-") for jar in jars):
        raise SystemExit("Не удалось скачать Forge")
    return jars


def read_official_classes(client_txt: Path) -> dict[str, str]:
    """Mojang client.txt: official -> obf, инвертируем в obf -> official."""
    result: dict[str, str] = {}
    pattern = re.compile(r"^(\S+) -> (\S+):$")
    for line in client_txt.read_text("utf8", errors="replace").splitlines():
        match = pattern.match(line)
        if match:
            official, obf = match.group(1), match.group(2)
            result[obf.replace(".", "/")] = official.replace(".", "/")
    return result


def write_mappings(target: Path, official_by_obf: dict[str, str]) -> None:
    tsrg = download(MCPCONFIG, CACHE / f"joined-{MC_VERSION}.tsrg")
    fields = 0
    methods = 0
    classes = 0
    with open(target, "w", encoding="utf8") as out:
        owner = None
        for line in tsrg.read_text("utf8").splitlines():
            if not line or line.startswith("tsrg2"):
                continue
            if not line.startswith("\t"):
                owner = line.split(" ")[0]
                official = official_by_obf.get(owner)
                if official and official != owner:
                    out.write(f"C\t{owner}\t{official}\n")
                    classes += 1
                continue
            if line.startswith("\t\t") or owner is None:
                continue  # static/параметры
            parts = line[1:].split(" ")
            if len(parts) == 3:  # поле: obf srg id
                out.write(f"F\t{owner}\t{parts[0]}\t{parts[1]}\n")
                fields += 1
            elif len(parts) >= 4:  # метод: obf desc srg id
                if parts[1] in ("<init>", "<clinit>") or parts[2] in ("<init>", "<clinit>"):
                    continue
                out.write(f"M\t{owner}\t{parts[0]}\t{parts[1]}\t{parts[2]}\n")
                methods += 1
    log("mappings:", classes, "классов,", fields, "полей,", methods, "методов")


def remap_minecraft(client: Path, mappings_tsv: Path, asm: list[Path], java: str, javac: str) -> Path:
    stamp = hashlib.sha256(
        (MC_VERSION + str(mappings_tsv.stat().st_size) + str(client.stat().st_size)).encode()
    ).hexdigest()[:12]
    target = CACHE / "minecraft" / f"client-{MC_VERSION}-official-srg-{stamp}.jar"
    if target.is_file() and target.stat().st_size > 0:
        log("remapped jar уже есть:", target.name)
        return target

    source = ROOT / "tools" / "remap" / "Remap.java"
    classes = CACHE / "remap-classes"
    if classes.exists():
        shutil.rmtree(classes)
    classes.mkdir(parents=True)
    separator = ";" if os.name == "nt" else ":"
    classpath = separator.join(str(jar) for jar in asm)
    subprocess.run([javac, "-nowarn", "-cp", classpath, "-d", str(classes), str(source)], check=True)
    log("remap:", client.name, "->", target.name)
    subprocess.run([java, "-cp", separator.join([str(classes), classpath]), "Remap",
                    str(client), str(target), str(mappings_tsv)], check=True)
    if not zipfile.ZipFile(target).namelist():
        raise SystemExit("Пустой remapped jar")
    return target


def java_bin(name: str) -> str:
    home = os.environ.get("JAVA_HOME")
    if home:
        candidate = Path(home) / "bin" / (name + (".exe" if os.name == "nt" else ""))
        if candidate.is_file():
            return str(candidate)
    found = shutil.which(name)
    if not found:
        raise SystemExit(f"{name} не найден: нужен JDK 17 (JAVA_HOME)")
    return found


def compile_stubs(javac: str, classpath: list[Path]) -> Path:
    """Компилирует заглушки (например, net.minecraftforge.api.distmarker.Dist)."""
    out = CACHE / "stubs"
    sources = sorted((ROOT / "tools" / "stubs").rglob("*.java"))
    if not sources:
        return out
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    separator = ";" if os.name == "nt" else ":"
    subprocess.run([javac, "-nowarn", "-d", str(out),
                    "-cp", separator.join(str(jar) for jar in classpath), *map(str, sources)], check=True)
    log("stubs:", len(sources), "файлов")
    return out


def compile_sources(classpath: list[Path], out: Path) -> None:
    sources = sorted((MOD / "src").glob("*.java"))
    if not sources:
        raise SystemExit("В mod/src нет исходников")
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    separator = ";" if os.name == "nt" else ":"
    command = [
        java_bin("javac"), "-proc:none", "-encoding", "UTF-8", "-nowarn",
        "-d", str(out), "-cp", separator.join(str(path) for path in classpath),
        *[str(source) for source in sources],
    ]
    log("javac:", len(sources), "файлов")
    if subprocess.run(command).returncode != 0:
        raise SystemExit("Компиляция не удалась")


def read_version(override: str | None) -> str:
    return override or os.environ.get("PRESENCE_VERSION") or (MOD / "version.txt").read_text("utf8").strip()


def check_dialogue() -> None:
    sys.path.insert(0, str(ROOT / "tools"))
    import check_dialogue as checker
    if checker.main() != 0:
        raise SystemExit("Проверка озвучки не пройдена")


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
        jar.writestr("META-INF/mods.toml",
                     (MOD / "META-INF" / "mods.toml").read_text("utf8")
                     .replace('version="0.0.0"', f'version="{version}"'))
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
        if jar.testzip():
            raise SystemExit("Повреждённый jar")
        names = jar.namelist()
        if len(names) != len(set(names)):
            raise SystemExit("Дубликаты в jar")
        if f'version="{version}"' not in jar.read("META-INF/mods.toml").decode("utf8"):
            raise SystemExit("Версия не попала в mods.toml")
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

    java = java_bin("java")
    javac = java_bin("javac")
    log("Minecraft", MC_VERSION, "+ Forge", FORGE_VERSION)
    client, libraries, official = minecraft()
    forge = forge_and_asm()

    mappings_tsv = CACHE / f"mappings-{MC_VERSION}.tsv"
    if not mappings_tsv.is_file():
        official_by_obf = read_official_classes(official)
        log("официальные имена:", len(official_by_obf))
        write_mappings(mappings_tsv, official_by_obf)
    asm = [jar for jar in forge if jar.name.startswith("asm")]
    remapped = remap_minecraft(client, mappings_tsv, asm, java, javac)

    with zipfile.ZipFile(remapped) as jar:
        names = set(jar.namelist())
    required = ["net/minecraft/client/Minecraft.class", "net/minecraft/world/level/Level.class",
                "net/minecraft/client/model/geom/builders/MeshDefinition.class"]
    missing = [name for name in required if name not in names]
    if missing:
        raise SystemExit(f"В remapped jar нет классов: {missing}")

    classpath = [remapped, *libraries, *forge]
    stubs = compile_stubs(javac, classpath)
    classes = Path(options.out) / "classes"
    compile_sources([stubs, *classpath], classes)

    check_dialogue()
    version = read_version(options.version)
    log("version", version)
    pack(classes, version, Path(options.out) / f"Presence-Bridge-{version}.jar")
    log("Готово")


if __name__ == "__main__":
    sys.exit(main())
