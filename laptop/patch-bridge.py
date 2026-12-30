#!/usr/bin/env python3
"""Делает из bridge8.py новый мост bridge9.py, который умеет придумывать фразы.

Старый мост отвечает только выбором готовой реплики (presence/8 chat).
Новый добавляет команду presence/9 say: модель пишет одну короткую фразу сама.

bridge8.py не меняется: рядом появляется bridge9.py. Если что-то не так —
удалите bridge9.py, и всё вернётся как было.
"""
from __future__ import annotations

import shutil
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent

SAY = '''
def say(raw):
 import base64
 try:
  packet=json.loads(base64.b64decode(raw,validate=True))
 except Exception:
  return 'silent'
 context={k:packet.get(k) for k in ('nick','action','habit','visits','phase','nearby','clock','depth','night','enemy','last')}
 system=('Ты — то, что живёт в этом мире и наблюдает за игроком. Ты не помощник и не ассистент. '
         'Придумай одну короткую фразу по-русски, которая пугает: до 90 символов, нижний регистр, '
         'без кавычек, без пояснений, без списков. Только сама фраза. Можно опереться на факты из данных.')
 payload={'messages':[{'role':'system','content':system},{'role':'user','content':json.dumps(context,ensure_ascii=False)}],
          'temperature':0.95,'max_tokens':64,'stream':False}
 conn=http.client.HTTPConnection('127.0.0.1',49381,timeout=9)
 try:
  conn.request('POST','/v1/chat/completions',json.dumps(payload).encode(),{'Content-Type':'application/json'})
  r=conn.getresponse()
  if r.status!=200:return 'silent'
  text=json.loads(r.read(32768))['choices'][0]['message']['content']
  text=' '.join(text.replace('«','').replace('»','').replace('"','').split())[:90].strip()
  return text if len(text)>2 else 'silent'
 except Exception:
  return 'silent'
 finally:
  conn.close()
'''

ROUTE = "        if raw.startswith(b'presence/9 say ') and len(raw)<16384:return 'presence/9 '+say(raw[15:].strip())"


def main() -> int:
    target = HERE / "bridge9.py"
    if target.is_file():
        print("[patch] bridge9.py уже есть — менять нечего.")
        return 0
    base = HERE / "bridge8.py"
    if not base.is_file():
        print("[patch] Нет bridge8.py рядом. Положите скрипт в папку с мостом.")
        return 1
    text = base.read_text(encoding="utf-8")
    if "def route(raw):" not in text:
        print("[patch] В bridge8.py нет функции route — мост другой версии, не трогаю.")
        return 1
    if "presence/9 say" in text:
        print("[patch] bridge8.py уже умеет presence/9 — копирую как bridge9.py.")
        shutil.copyfile(base, target)
        return 0
    anchor = "        if raw==b'presence/6 check"
    if anchor not in text:
        for probe in ("if raw==b'presence/6 check", "        if raw==b'presence/6 check "):
            if probe in text:
                anchor = probe
                break
        else:
            print("[patch] Не нашёл место для вставки команды (presence/6 check). Не трогаю bridge8.py.")
            return 1
    patched = text.replace("def route(raw):", SAY.strip("\n") + "\n\ndef route(raw):", 1)
    patched = patched.replace(anchor, ROUTE + "\n" + anchor, 1)
    backup = HERE / "bridge8.py.bak"
    shutil.copyfile(base, backup)
    target.write_text(patched, encoding="utf-8")
    print("[patch] Готово: bridge9.py создан (копия bridge8.py в bridge8.py.bak).")
    print("[patch] Теперь мост умеет presence/9 say — существо сможет писать свои фразы.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
