#!/usr/bin/env python3
"""Verifica los binarios nativos de EEPROM Flasher (5 ABI, 16 KiB, sin RPATH)."""
import argparse
import re
import subprocess
import tempfile
import zipfile
from pathlib import Path

MACHINES = {
    "armeabi-v7a": (32, "ARM"),
    "arm64-v8a": (64, "AArch64"),
    "x86": (32, "Intel 80386"),
    "x86_64": (64, "Advanced Micro Devices X86-64"),
    "riscv64": (64, "RISC-V"),
}

TOOLS = ["minipro_bin"]
SHARED = {"libusb_1_0.so": "libusb-1.0.so"}
SYSTEM = {"libc.so", "libdl.so", "liblog.so", "libandroid.so", "libm.so", "libz.so"}
REQUIRED = {"lib" + tool + ".so" for tool in TOOLS} | set(SHARED)


def inspect(directory, abi, archive_mode=False):
    bits, machine = MACHINES[abi]
    available = {f.name for f in directory.glob("*.so")}
    shared = SHARED.copy()
    if archive_mode:
        shared["libmini.so"] = "libmini.so"
        # DataStore solo se incluye si el grafo de Gradle lo aporta en ARM/x86.
        if abi == "riscv64" or "libdatastore_shared_counter.so" in available:
            shared["libdatastore_shared_counter.so"] = "libdatastore_shared_counter.so"
    expected = REQUIRED | set(shared)
    if missing := expected - available:
        raise ValueError(f"{abi}: faltan {sorted(missing)}")
    extras = available - expected
    if extras:
        raise ValueError(f"{abi}: sobran {sorted(extras)}")

    for name in sorted(expected):
        path = directory / name
        info = subprocess.check_output(
            ["readelf", "-Whld", str(path)], env={"LC_ALL": "C"}, text=True
        )
        if not re.search(r"Machine:\s+" + re.escape(machine) + r"\s*$", info, re.M) or not re.search(
            rf"Class:\s+ELF{bits}\b", info
        ):
            raise ValueError(f"{abi}/{name}: ABI incorrecta")
        if not re.search(r"Type:\s+DYN\b", info):
            raise ValueError(f"{abi}/{name}: no es DYN/PIE")
        loads = []
        for line in info.splitlines():
            if line.strip().startswith("LOAD "):
                fields = line.split()
                align = int(fields[-1], 16)
                if (int(fields[2], 16) - int(fields[1], 16)) % 16384:
                    raise ValueError(f"{abi}/{name}: segmento LOAD incongruente para 16 KiB")
                loads.append(align)
        if not loads or min(loads) < 16384:
            raise ValueError(f"{abi}/{name}: alineación menor de 16 KiB")
        if re.search(r"\((RUNPATH|RPATH)\)", info):
            raise ValueError(f"{abi}/{name}: contiene RPATH/RUNPATH")

        linker = "/system/bin/linker" + ("64" if bits == 64 else "")
        if name in shared:
            if "Requesting program interpreter" in info:
                raise ValueError(f"{abi}/{name}: una librería no debe tener intérprete")
            soname = re.search(r"\(SONAME\).*?\[(.+?)\]", info)
            expected_soname = shared[name]
            if not soname or soname.group(1) != expected_soname:
                raise ValueError(
                    f"{abi}/{name}: SONAME {soname.group(1) if soname else None}, esperado {expected_soname}"
                )
        else:
            if f"Requesting program interpreter: {linker}]" not in info:
                raise ValueError(f"{abi}/{name}: falta el intérprete {linker}")

        needed = set(re.findall(r"\(NEEDED\).*?\[(.+?)\]", info))
        if name == "libminipro_bin.so" and not {"libusb-1.0.so", "libz.so"} <= needed:
            raise ValueError(f"{abi}: MiniPro no enlaza con libusb y zlib")
        # Exigir el SONAME exacto que crean los enlaces de la aplicación.
        unknown = needed - SYSTEM - set(shared.values())
        if unknown:
            raise ValueError(f"{abi}/{name}: faltan {sorted(unknown)}")

    binary = (directory / "libminipro_bin.so").read_bytes()
    if b"/data/data/com.diamon.mini/files/usr/share/minipro" not in binary:
        raise ValueError(f"{abi}: directorio de las bases de datos incorrecto")
    usb = (directory / "libusb_1_0.so").read_bytes()
    if not all(x in usb for x in (b"ANDROID_USB_FD", b"LIBUSB-HACK", b"libusb_wrap_sys_device")):
        raise ValueError(f"{abi}: falta el parche USB de Android")
    print(f"{abi}: MiniPro + libusb, 16 KiB y parche USB correctos")
    return REQUIRED


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("path", type=Path, help="APK, AAB o directorio jniLibs/<abi>")
    parser.add_argument("--without-riscv", action="store_true", help="Validar el paquete de cuatro ABI")
    options = parser.parse_args()
    path = options.path
    if path.is_dir():
        abi = path.resolve().name
        if abi in MACHINES:
            inspect(path, abi)
        else:
            for target in MACHINES:
                if target != "riscv64" or not options.without_riscv:
                    inspect(path / target, target)
        return
    with zipfile.ZipFile(path) as archive, tempfile.TemporaryDirectory() as temp:
        prefix = "base/lib/" if path.suffix == ".aab" else "lib/"
        abis = set()
        for item in archive.namelist():
            if item.startswith(prefix) and item.endswith(".so"):
                parts = item[len(prefix):].split("/")
                if len(parts) != 2 or parts[0] not in MACHINES:
                    raise ValueError(f"Ruta de biblioteca inesperada: {item}")
                abis.add(parts[0])
                archive.extract(item, temp)
        expected = set(MACHINES) - ({"riscv64"} if options.without_riscv else set())
        if abis != expected:
            raise ValueError(f"ABI en {path}: {abis}, esperadas {expected}")
        per_abi = {}
        for abi in sorted(abis):
            per_abi[abi] = inspect(Path(temp) / prefix / abi, abi, archive_mode=True)
        reference = next(iter(per_abi.values()))
        for abi, libs in per_abi.items():
            if libs != reference:
                raise ValueError(f"Paridad ABI rota en {abi}: faltan {reference - libs}, sobran {libs - reference}")


if __name__ == "__main__":
    main()
