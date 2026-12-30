#!/usr/bin/env python3
"""Проверяет, что каждая реплика, которую мод может произнести, озвучена.

Мод не синтезирует речь во время игры: голос всегда один из двух записанных
(«a» и «b»). Поэтому любая тема из Dialogue.bank обязана ссылаться только на
озвученные id, иначе в игре наступит тишина.

Запуск: python tools/check_dialogue.py
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DIALOGUE = ROOT / "mod" / "src" / "Dialogue.java"
ASSETS = ROOT / "mod" / "assets" / "presence_bridge"
SOUNDS = ASSETS / "sounds.json"

ADD = re.compile(r'add\("([a-zA-Z_]+)",([0-9,\s]+)\)')
QUOTED = re.compile(r'"(?:[^"\\]|\\.)*"')


def extra_line_count(source: str) -> int:
    start = source.index("static final String[] extra={")
    end = source.index("};", start)
    return len(QUOTED.findall(source[start:end]))


def valid_ids(source: str) -> set[int]:
    """Повторяет Dialogue.valid(): 0..10 без 3 и 73..11+extra-1."""
    ids = {i for i in range(11) if i != 3}
    ids.update(range(73, 11 + extra_line_count(source)))
    return ids


def main() -> int:
    source = DIALOGUE.read_text("utf8")
    sounds = json.loads(SOUNDS.read_text("utf8"))
    valid = valid_ids(source)

    problems: list[str] = []
    used: set[int] = set()
    for topic, raw in ADD.findall(source):
        for value in raw.split(","):
            value = value.strip()
            if not value:
                continue
            line = int(value)
            used.add(line)
            if line not in valid:
                problems.append(f"{topic}: id {line} вне диапазона Dialogue.valid")
            for voice in ("a", "b"):
                key = f"{voice}{line}"
                if key not in sounds:
                    problems.append(f"{topic}: нет звука {key} для id {line}")
                elif not (ASSETS / "sounds" / f"{key}.ogg").is_file():
                    problems.append(f"{topic}: отсутствует файл sounds/{key}.ogg")

    for name in sounds:
        if not (ASSETS / "sounds" / f"{name}.ogg").is_file():
            problems.append(f"sounds.json: нет файла sounds/{name}.ogg")

    if problems:
        print("Озвучка не сходится:")
        for problem in problems:
            print(" -", problem)
        return 1

    unused = sorted(valid - used)
    print(f"Диалоги: {len(used)} озвученных id в {len(ADD.findall(source))} темах, "
          f"{len(sounds)} звуков, не задействовано id: {len(unused)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
