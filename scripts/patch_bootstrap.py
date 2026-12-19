import sys, zipfile, tempfile, os
from pathlib import Path

zip_path = Path(sys.argv[1])
new_pkg = sys.argv[2]
old_bytes = b"/data/data/com.termux"
new_bytes = f"/data/data/{new_pkg}".encode()
assert len(old_bytes) == len(new_bytes), "Package name length mismatch"

patched = 0
fd, tmp_name = tempfile.mkstemp(dir=zip_path.parent, suffix=".zip")
os.close(fd)
try:
    with zipfile.ZipFile(zip_path, "r") as zin, zipfile.ZipFile(tmp_name, "w") as zout:
        for info in zin.infolist():
            data = zin.read(info.filename)
            count = data.count(old_bytes)
            if count:
                data = data.replace(old_bytes, new_bytes)
                patched += count
            zout.writestr(info, data)
    os.replace(tmp_name, zip_path)
    print(f"Patched {patched} occurrences in {zip_path.name} -> {new_pkg}")
except Exception:
    os.unlink(tmp_name)
    raise
