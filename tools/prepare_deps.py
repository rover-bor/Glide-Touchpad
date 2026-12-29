"""Verify and stage Glide's runtime dependencies for javac, D8 and APK packaging."""

import hashlib
from io import BytesIO
from pathlib import Path
import shutil
import sys
from urllib.request import urlopen
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / ".build" / "adbkit"
JITPACK = "https://jitpack.io/com/github/MuntashirAkon/"
CENTRAL = "https://repo.maven.apache.org/maven2/"

ARTIFACTS = (
    ("libadb.aar", JITPACK + "libadb-android/3.1.1/libadb-android-3.1.1.aar",
     "e6fcb495a20a507ca4a125afc9c554e838a84b3a15fbcc29f7deafd0f88bbb58"),
    ("spake2.aar", JITPACK + "spake2-java/spake2-android/2.2.1/spake2-android-2.2.1.aar",
     "8798fb6c04b5d53a6307ed9481e9afe563227abd4e8b9e917c8514fa850071bb"),
    ("conscrypt.aar", CENTRAL + "org/conscrypt/conscrypt-android/2.5.3/conscrypt-android-2.5.3.aar",
     "551ae4e301c571760d1791e647db6ed1dcb10d34dcae7aa12b67f220f2ce98d1"),
    ("bcprov.jar", CENTRAL + "org/bouncycastle/bcprov-jdk15to18/1.81/bcprov-jdk15to18-1.81.jar",
     "0ef9c4d9536719aaa1c92a7c694d87981fa9d4d64dd9479cc322a08aebbc651e"),
)


def verify(path, expected):
    if hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        raise SystemExit(f"SHA-256 mismatch for {path}. Check the artifact before rebuilding.")


def stage_libadb(classes, dest):
    # Glide compiles its per-identity SslUtils from src/. Keep the verified
    # AAR intact and omit only the replaced class and its anonymous classes.
    base = "io/github/muntashirakon/adb/SslUtils"
    replaced = {base + suffix for suffix in (".class", "$1.class", "$2.class")}
    with ZipFile(BytesIO(classes)) as src, ZipFile(dest, "w") as out:
        if not replaced.issubset(src.namelist()):
            raise SystemExit("Unexpected LibADB classes. Review the SslUtils replacement.")
        for entry in src.infolist():
            if entry.filename not in replaced:
                out.writestr(entry, src.read(entry))


def prepare(work):
    jars = work / "deps"
    package = work / "package"
    jars.mkdir()
    package.mkdir()
    CACHE.mkdir(parents=True, exist_ok=True)
    for name, url, digest in ARTIFACTS:
        cached = CACHE / name
        if not cached.is_file():
            print(f"Downloading {name} from {url}", flush=True)
            tmp = work / name
            with urlopen(url, timeout=120) as src, tmp.open("wb") as dst:
                shutil.copyfileobj(src, dst)
            verify(tmp, digest)
            tmp.replace(cached)
        verify(cached, digest)
        if cached.suffix == ".jar":
            shutil.copyfile(cached, jars / name)
            continue
        with ZipFile(cached) as archive:
            classes = archive.read("classes.jar")
            dest = jars / (cached.stem + ".jar")
            if name == "libadb.aar":
                stage_libadb(classes, dest)
            else:
                dest.write_bytes(classes)
            for entry in archive.namelist():
                if entry.startswith("jni/") and entry.endswith(".so"):
                    _, abi, filename = entry.split("/")
                    target = package / "lib" / abi / filename
                    target.parent.mkdir(parents=True, exist_ok=True)
                    target.write_bytes(archive.read(entry))
    # D8 only emits bytecode. Preserve Conscrypt's version resource and the licenses.
    with ZipFile(jars / "conscrypt.jar") as jar:
        jar.extract("org/conscrypt/conscrypt.properties", package)
    shutil.copytree(ROOT / "docs" / "third-party", package / "assets" / "third-party")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: prepare_deps.py <fresh build directory>")
    prepare(Path(sys.argv[1]))
