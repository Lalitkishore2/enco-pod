"""Build and smoke-test a portable Windows folder and ZIP using the local venv."""

import os
import shutil
import subprocess
import sys
from importlib import metadata
from pathlib import Path
from zipfile import ZipFile


def package():
    root = Path(__file__).resolve().parent
    os.chdir(root)
    destination = root / "dist" / "EncoPod"
    if (
        destination.resolve() != destination
        or destination.exists()
        and not (destination / "EncoPod.exe").is_file()
    ):
        raise ValueError(
            "Expected the generated dist/EncoPod folder. Choose an empty build location."
        )
    subprocess.run(
        [
            sys.executable,
            "-m",
            "PyInstaller",
            "--windowed",
            "--onedir",
            "--noupx",
            "--noconfirm",
            "--icon",
            "EncoPod.ico",
            "--name",
            "EncoPod",
            "--add-data",
            "../art/buds.png;.",
            "--add-data",
            "../android/app/src/main/res/font/manrope.ttf;.",
            "--hidden-import",
            "winrt.windows.foundation",
            "--hidden-import",
            "winrt.windows.foundation.collections",
            "--exclude-module",
            "PySide6.QtNetwork",
            "--exclude-module",
            "PySide6.QtQml",
            "app.py",
        ],
        check=True,
    )
    licenses = destination / "licenses"
    shutil.copytree("licenses", licenses, dirs_exist_ok=True)
    shutil.copy(Path(sys.base_prefix) / "LICENSE.txt", licenses / "Python.txt")
    shutil.copy("../android/app/src/main/res/raw/manrope_license.txt", licenses)
    for name in (
        "comtypes",
        "pycaw",
        "psutil",
        "typing-extensions",
        "winrt-runtime",
        "winrt-Windows.Media.Control",
        "winrt-Windows.Foundation",
        "winrt-Windows.Foundation.Collections",
        "winrt-Windows.Storage.Streams",
        "pyinstaller",
    ):
        p = metadata.distribution(name)
        for file in p.files or []:
            if file.name in ("LICENSE.txt", "LICENSE", "COPYING.txt"):
                shutil.copy(file.locate(), licenses / (name + ".txt"))
                break
    shutil.copy("README.md", destination / "README.md")
    subprocess.run(
        [str(destination / "EncoPod.exe"), "--check"],
        env={**os.environ, "QT_QPA_PLATFORM": "offscreen"},
        check=True,
        timeout=60,
    )
    archive = shutil.make_archive("dist/EncoPod-Windows", "zip", "dist", "EncoPod")
    with ZipFile(archive) as check:
        if check.testzip() is not None or "EncoPod/EncoPod.exe" not in check.namelist():
            raise ValueError("Invalid package")
    print("Verified", archive)


if __name__ == "__main__":
    package()
