# The Presence • Bridge

Хоррор-мод для **Minecraft 1.20.1 / Forge 47.x**: сущность охотится на игроков,
разговаривает с ними вслух, копирует их облик и голос, а в кооперативе обе жертвы
переживают одну и ту же встречу.

## Скачать

Готовый jar лежит в релизах: [github.com/t1m1kk/horror/releases](https://github.com/t1m1kk/horror/releases).

Установка:

1. Закрой Minecraft.
2. Удали старый `Presence-Bridge-*.jar` из папки `mods` профиля и положи новый.
3. Запусти игру. У всех участников должна быть **одна и та же версия** мода.

Ничего, кроме jar, менять не нужно: мост на ноутбуке (Qwen/Whisper) не обновляется.

## Связь на ноутбуке (Alienware)

Мост запускается двойным кликом, без Codex и консольных команд.
В релизе лежит `Presence-Laptop-Start.zip` — распакуй его в папку, где лежат
`bridge8.py`, `lines.json`, `lore.json` и сертификаты `pc.pem`, `alienware.pem`,
`alienware.key`, затем запускай:

* `start-presence.bat` — поднимает Qwen (127.0.0.1:49381), Whisper
  (127.0.0.1:49382) и мост (`192.168.1.104:48731`). Готово, когда в окне
  появится `READY presence/8`. Окно держать открытым во время игры.
* `stop-presence.bat` — остановить всё.

Подробности и разбор частых ошибок — `laptop/КАК-ЗАПУСТИТЬ-СВЯЗЬ.txt`.

## Команды

| Команда | Что делает |
|---|---|
| `/presencecheck` | проверка связи с ноутбуком (Qwen) |
| `/presence mode mixed\|voice\|chat\|silent` | как персонаж отвечает: голос, чат, оба или молча |
| `/presence voice a\|b` | выбрать тембр голоса |
| `/presence sample a\|b` | прослушать тембр |
| `/presence mic on\|off` | включить/выключить микрофон |
| `/presence mic list` | список входов, `/presence mic use 2` — выбрать |
| `/presence memory on\|off\|clear` | запоминать фразы игрока и повторять их его голосом |
| `/presence relay on\|off` | хозяину мира: распознавать речь напарника через свой ПК |
| `/presence test on\|off` | тестовый режим (отвечает на каждую реплику) |
| `/presence debug spawn\|approach\|copy\|restore\|clear\|line` | отладка: показать двойника |

## Сборка

Пересобрать jar можно без ForgeGradle — нужен только JDK 17 и интернет:

```bash
python tools/build_mod.py          # build/Presence-Bridge-<версия>.jar
python tools/check_dialogue.py     # проверка, что все реплики озвучены
```

`tools/build_mod.py` скачивает Minecraft 1.20.1 и Forge 47.2.0, переименовывает
классы Minecraft в официальные имена (методы/поля остаются SRG, как в продакшене),
компилирует `mod/src/*.java` обычным `javac` и пакует jar с ресурсами из `mod/assets`.

CI (`.github/workflows/build.yml`) делает это на каждый пуш, публикует jar в релиз
`v<версия>` и складывает лог сборки в ветку `ci-logs`.

## Структура

```
mod/src/       исходники мода (Presence, Shared, Hunt, Figure, Dialogue, Speech, ...)
mod/assets/    звуки (голоса a/b), текстуры, sounds.json
mod/version.txt  версия, попадает в mods.toml
tools/         сборка, проверки, вспомогательные скрипты
laptop/        скрипты запуска связи на ноутбуке (Qwen + Whisper + мост)
docs/          состояние проекта и changelog
```

## Ограничения

- Сборка и запуск игры в песочнице агента невозможны: мод проверяется в Minecraft вручную.
- Голос персонажа — только записанные файлы `a`/`b`; новые реплики добавляются
  через `audio.py`/`render.ps1` из исходного архива, синтез во время игры отключён.
