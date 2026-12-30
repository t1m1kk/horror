#!/usr/bin/env python3
"""Прокси моделей для моста: 127.0.0.1:49381 -> облако (если задано) -> локальная llama.cpp.

Мост (bridge8.py) умеет говорить только с 127.0.0.1:49381 и ничего не знает
ни про интернет, ни про ключи. Поэтому на этом порту поднимается прокси:
часть запросов уходит в облако, остальные и все неудачные — на локальную
модель, которую лаунчер держит на 127.0.0.1:49391.

Настройки — в llm.ini (рядом со скриптом), ключ — в llm.key.
Без llm.ini или при enabled=0 прокси не нужен: лаунчер поднимает только локальную модель.
"""
from __future__ import annotations

import argparse
import configparser
import json
import os
import random
import sys
import threading
import time
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

HERE = Path(__file__).resolve().parent
LOG_DIR = HERE / "logs"
USAGE_FILE = LOG_DIR / "llm-usage.json"
LOG_FILE = LOG_DIR / "llm.log"

_lock = threading.Lock()
_blocked_until = 0.0


def log(message: str) -> None:
    try:
        LOG_DIR.mkdir(parents=True, exist_ok=True)
        with LOG_FILE.open("a", encoding="utf-8") as handle:
            handle.write(time.strftime("%Y-%m-%d %H:%M:%S ") + message + "\n")
    except OSError:
        pass


def read_key() -> str:
    env = os.environ.get("PRESENCE_LLM_KEY", "").strip() or os.environ.get("OPENROUTER_API_KEY", "").strip()
    if env:
        return env
    for name in ("llm.key", "llm.key.txt"):
        path = HERE / name
        if path.is_file():
            return path.read_text(encoding="utf-8").strip()
    return ""


def load_config(path: Path) -> configparser.ConfigParser:
    parser = configparser.ConfigParser()
    if path.is_file():
        parser.read(path, encoding="utf-8")
    return parser


def usage() -> tuple[str, int]:
    today = time.strftime("%Y-%m-%d")
    try:
        data = json.loads(USAGE_FILE.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        data = {}
    return today, int(data.get(today, 0))


def bump(today: str, count: int) -> None:
    try:
        data = {}
        if USAGE_FILE.is_file():
            try:
                data = json.loads(USAGE_FILE.read_text(encoding="utf-8"))
            except ValueError:
                data = {}
        data[today] = count
        for key in list(data):
            if key < today:
                data.pop(key, None)
        LOG_DIR.mkdir(parents=True, exist_ok=True)
        USAGE_FILE.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
    except OSError:
        pass


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    args: argparse.Namespace

    def log_message(self, fmt: str, *values) -> None:
        pass

    def _send(self, status: int, body: bytes) -> None:
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:
        if self.path.startswith("/health"):
            self._send(200, json.dumps({"ok": True, "remote": bool(self.args.key)}).encode())
            return
        self._local(None, "GET")

    def do_POST(self) -> None:
        length = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(length) if length else b""
        if not self.path.startswith("/v1/chat"):
            self._send(404, b'{"error":"not found"}')
            return
        try:
            payload = json.loads(body or b"{}")
        except ValueError:
            payload = {}
        payload["stream"] = False
        started = time.time()
        if self._remote_allowed():
            try:
                self._send(200, self._remote(payload))
                log(f"remote ok {int((time.time()-started)*1000)}ms {self.args.model}")
                return
            except Exception as error:  # noqa: BLE001 — любой сбой = откат на локальную
                log(f"remote failed {type(error).__name__}: {error}")
        self._local(json.dumps(payload).encode("utf-8"), "POST", started)

    def _remote_allowed(self) -> bool:
        global _blocked_until
        if not self.args.key or not self.args.endpoint or time.time() < _blocked_until:
            return False
        if random.random() >= self.args.share:
            return False
        with _lock:
            today, used = usage()
            if used >= self.args.daily_cap:
                return False
            bump(today, used + 1)
        return True

    def _remote(self, payload: dict) -> bytes:
        global _blocked_until
        payload = dict(payload)
        payload["model"] = self.args.model
        payload.setdefault("max_tokens", 64)
        headers = {"Authorization": f"Bearer {self.args.key}"}
        if "openrouter.ai" in self.args.endpoint:
            headers["HTTP-Referer"] = "https://github.com/t1m1kk/horror"
            headers["X-Title"] = "The Presence"
        request = urllib.request.Request(
            self.args.endpoint,
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json", **headers},
            method="POST",
        )
        try:
            with urllib.request.urlopen(request, timeout=self.args.remote_timeout) as reply:
                return reply.read()
        except urllib.error.HTTPError as error:
            if error.code in (401, 402, 403, 429):
                _blocked_until = time.time() + self.args.block_minutes * 60
                log(f"remote http {error.code}: пауза {self.args.block_minutes} мин")
            raise

    def _local(self, body: bytes | None, method: str, started: float | None = None) -> None:
        request = urllib.request.Request(
            f"http://127.0.0.1:{self.args.local_port}{self.path}",
            data=body,
            headers={"Content-Type": "application/json"},
            method=method,
        )
        try:
            with urllib.request.urlopen(request, timeout=self.args.local_timeout) as reply:
                answer = reply.read()
                if started:
                    log(f"local ok {int((time.time()-started)*1000)}ms")
                self._send(200, answer)
        except Exception as error:  # noqa: BLE001
            log(f"local failed {type(error).__name__}")
            self._send(503, json.dumps({"error": {"message": "local model unavailable"}}).encode())


def main() -> int:
    parser = argparse.ArgumentParser(description="облако + локальная модель на одном порту")
    parser.add_argument("--config", default=str(HERE / "llm.ini"))
    parser.add_argument("--port", type=int, default=49381)
    parser.add_argument("--local-port", type=int, default=49391)
    args = parser.parse_args()

    config = load_config(Path(args.config))
    section = config["remote"] if config.has_section("remote") else {}
    args.endpoint = (section.get("endpoint", "") if section else "").strip()
    args.model = (section.get("model", "") if section else "").strip() or "openai/gpt-oss-20b"
    args.share = float(section.get("share", "0.5") if section else 0.5)
    args.daily_cap = int(section.get("daily_cap", "800") if section else 800)
    args.block_minutes = int(section.get("block_minutes", "15") if section else 15)
    args.remote_timeout = float(section.get("timeout", "12") if section else 12)
    args.local_timeout = 20.0
    args.key = read_key()

    if not args.key or not args.endpoint:
        print("[llm] Облако не настроено: работаю только с локальной моделью.")
    else:
        today, used = usage()
        print(f"[llm] {args.model} @ {args.endpoint}")
        print(f"[llm] сегодня {used}/{args.daily_cap}, доля облака {args.share:.0%}")
    print(f"[llm] 127.0.0.1:{args.port} -> облако / локальная 127.0.0.1:{args.local_port}")

    Handler.args = args
    server = ThreadingHTTPServer(("127.0.0.1", args.port), Handler)
    server.daemon_threads = True
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    return 0


if __name__ == "__main__":
    sys.exit(main())
