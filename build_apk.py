#!/usr/bin/env python3
"""
Скрипт для упаковки Android-проекта в APK формат.

Ключевая особенность: ВСЕГДА заменяет classes.dex на актуальный с диска,
сохраняя бинарный манифест и ресурсы, скомпилированные aapt.

Структура проекта:
    /data/data/com.termux/files/home/ime-project/
    ├── TerminalIME.java
    ├── apk-build/
    │   ├── AndroidManifest.xml
    │   ├── classes.dex
    │   ├── android.jar
    │   ├── strings.xml
    │   ├── method.xml
    │   ├── res/
    │   │   ├── values/
    │   │   │   ├── strings.xml
    │   │   │   └── colors.xml
    │   │   ├── xml/
    │   │   │   └── method.xml
    │   │   └── drawable/
    │   │       └── ic_launcher.xml
    │   ├── assets/
    │   └── TerminalIME_compiled.apk  (создаётся aapt)
    └── build_apk.py
"""

import zipfile
import logging
import shutil
from pathlib import Path
from typing import Optional

# Настройка логирования
logging.basicConfig(
    level=logging.INFO,
    format='%(asctime)s - %(levelname)s - %(message)s'
)
logger = logging.getLogger(__name__)


def prepare_resources(build_dir: Path) -> Path:
    """
    Подготавливает структуру ресурсов для aapt.
    Копирует strings.xml и method.xml из корня apk-build/ в res/values/ и res/xml/.

    Args:
        build_dir: Путь к папке apk-build/

    Returns:
        Путь к папке res/
    """
    res_dir = build_dir / 'res'
    values_dir = res_dir / 'values'
    xml_dir = res_dir / 'xml'

    values_dir.mkdir(parents=True, exist_ok=True)
    xml_dir.mkdir(parents=True, exist_ok=True)

    # Копируем strings.xml в res/values/
    strings_in_root = build_dir / 'strings.xml'
    strings_in_res = values_dir / 'strings.xml'

    if strings_in_root.exists() and not strings_in_res.exists():
        shutil.copy2(strings_in_root, strings_in_res)
        logger.info(f"Скопирован strings.xml в {values_dir}")

    # Копируем method.xml в res/xml/
    method_in_root = build_dir / 'method.xml'
    method_in_res = xml_dir / 'method.xml'

    if method_in_root.exists() and not method_in_res.exists():
        shutil.copy2(method_in_root, method_in_res)
        logger.info(f"Скопирован method.xml в {xml_dir}")

    return res_dir


def package_apk(
    output_path: Path,
    manifest_path: Path,
    dex_path: Path,
    res_dir: Optional[Path] = None,
    assets_dir: Optional[Path] = None,
) -> None:
    """
    Пересобирает APK: берёт бинарную основу от aapt (манифест + resources.arsc),
    ВСЕГДА заменяет classes.dex на актуальный с диска и сохраняет прочие записи
    с их исходным методом сжатия.

    Args:
        output_path: Путь к APK-файлу, созданному aapt (TerminalIME_compiled.apk)
        manifest_path: Путь к AndroidManifest.xml (для проверки)
        dex_path: Путь к актуальному classes.dex
        res_dir: Опциональный путь к папке с ресурсами (res/)
        assets_dir: Опциональный путь к папке assets/

    Raises:
        FileNotFoundError: Если обязательные файлы не найдены
        PermissionError: Если нет прав на запись
    """
    # Проверяем наличие обязательных файлов
    if not manifest_path.exists():
        raise FileNotFoundError(f"Манифест не найден: {manifest_path}")
    if not dex_path.exists():
        raise FileNotFoundError(f"classes.dex не найден: {dex_path}")
    if not output_path.exists():
        raise FileNotFoundError(
            f"APK-основа не найдена: {output_path}. "
            f"Сначала выполни: aapt package -f -M AndroidManifest.xml -S res -A assets -I ./android.jar -F TerminalIME_compiled.apk"
        )

    logger.info(f"Читаю APK-основу: {output_path}")

    # 1. Читаем основу, отбрасывая СТАРЫЙ classes.dex
    entries: dict[zipfile.ZipInfo, bytes] = {}
    with zipfile.ZipFile(output_path, 'r') as zin:
        for info in zin.infolist():
            if info.filename == 'classes.dex':
                logger.info(f"Отброшен старый: classes.dex")
                continue
            entries[info] = zin.read(info.filename)

    logger.info(f"Сохранено записей из основы: {len(entries)}")

    # 2. Пишем во временный файл: сохранённые записи + НОВЫЙ dex
    tmp_path = output_path.with_suffix('.tmp')
    with zipfile.ZipFile(tmp_path, 'w') as zout:
        for info, data in entries.items():
            # writestr(info, data) сохраняет compress_type из исходника
            zout.writestr(info, data)

        # Добавляем НОВЫЙ classes.dex
        zout.write(dex_path, arcname='classes.dex',
                   compress_type=zipfile.ZIP_DEFLATED)
        logger.info(f"Добавлен новый: classes.dex ({dex_path.stat().st_size / 1024:.2f} KB)")

        # Добавляем ресурсы, если папка указана и существует
        if res_dir and res_dir.exists():
            res_count = 0
            for file_path in res_dir.rglob('*'):
                if file_path.is_file():
                    arcname = file_path.relative_to(res_dir.parent).as_posix()
                    # Проверяем, нет ли уже такой записи
                    if not any(e.filename == arcname for e in entries.keys()):
                        zout.write(file_path, arcname=arcname,
                                   compress_type=zipfile.ZIP_DEFLATED)
                        res_count += 1
            logger.info(f"Добавлено ресурсов: {res_count}")
        elif res_dir:
            logger.warning(f"Папка ресурсов не найдена: {res_dir}")

        # Добавляем assets, если папка указана и существует
        if assets_dir and assets_dir.exists():
            assets_count = 0
            for file_path in assets_dir.rglob('*'):
                if file_path.is_file():
                    arcname = file_path.relative_to(assets_dir.parent).as_posix()
                    if not any(e.filename == arcname for e in entries.keys()):
                        zout.write(file_path, arcname=arcname,
                                   compress_type=zipfile.ZIP_DEFLATED)
                        assets_count += 1
            logger.info(f"Добавлено assets: {assets_count}")

    # 3. Атомарно заменяем оригинал
    tmp_path.replace(output_path)

    logger.info(f"✓ APK пересобран (classes.dex заменён): {output_path}")
    logger.info(f"  Размер: {output_path.stat().st_size / 1024:.2f} KB")


if __name__ == '__main__':
    # Абсолютный путь к проекту
    base_dir = Path('/data/data/com.termux/files/home/ime-project')
    build_dir = base_dir / 'apk-build'

    logger.info(f"Базовая директория: {base_dir}")
    logger.info(f"Директория сборки: {build_dir}")

    # Подготавливаем структуру ресурсов
    res_dir = prepare_resources(build_dir)

    package_apk(
        output_path=build_dir / 'TerminalIME_compiled.apk',
        manifest_path=build_dir / 'AndroidManifest.xml',
        dex_path=base_dir / 'out-dex' / 'classes.dex',
        res_dir=res_dir,
        assets_dir=build_dir / 'assets',
    )
