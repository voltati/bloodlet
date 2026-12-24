"""Compatibility for the emulator only. Never change Blood's cached objects."""
import subprocess
import sys
import tempfile
import shlex
from pathlib import Path

clang, *args = sys.argv[1:]
args[:1] = shlex.split(Path(args[0][1:]).read_text())
with tempfile.TemporaryDirectory(dir=".") as scratch:
    for i, name in enumerate(args):
        if not name.endswith(".o") or not Path(name).is_file():
            continue
        if b"aarch64.neon." not in Path(name).read_bytes():
            continue
        ir = subprocess.check_output([clang, "-S", "-emit-llvm", "-x", "ir", name, "-o", "-"], text=True)
        ir = ir.replace("@llvm.aarch64.neon.addp.v16i8", "@bench_pairwise")
        ir = ir.replace("@llvm.aarch64.neon.tbl1.v16i8", "@bench_lookup")
        if "@llvm.aarch64.neon." in ir:
            raise RuntimeError("Unknown NEON intrinsic")
        path = Path(scratch) / f"{i}.ll"
        path.write_text(ir)
        args[i] = str(path)
    compat = Path(__file__).with_name("bench-vector.c")
    sys.exit(subprocess.call([clang, "-O3", "-fPIC", "-flto=full", *args, str(compat)]))
