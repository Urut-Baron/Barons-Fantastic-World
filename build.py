"""Package the NeoForge resource mod. Run with Python 3 from any directory."""
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

root = Path(__file__).resolve().parent
resources = root / 'src' / 'main' / 'resources'
artifact = root / 'build' / 'libs' / 'barons-fantastic-world-1.21.1-0.2.0-alpha.1.jar'
artifact.parent.mkdir(parents=True, exist_ok=True)
with ZipFile(artifact, 'w') as jar:
    for path in sorted(resources.rglob('*')):
        if path.is_file():
            entry = ZipInfo(path.relative_to(resources).as_posix(), (2024, 8, 8, 0, 0, 0))
            entry.external_attr = 0o100644 << 16
            jar.writestr(entry, path.read_bytes(), compress_type=ZIP_DEFLATED)
print(artifact)
