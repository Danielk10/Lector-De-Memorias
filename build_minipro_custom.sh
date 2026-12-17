#!/bin/sh
# Termux no tiene /bin/bash ni /usr/bin/env; reejecutamos con bash.
if [ -z "${BASH_VERSION:-}" ]; then
    if [ -x /data/data/com.termux/files/usr/bin/bash ]; then
        exec /data/data/com.termux/files/usr/bin/bash "$0" "$@"
    fi
    exec bash "$0" "$@"
fi
set -euo pipefail

# ==========================================
# 0. RUTAS, VERSIONES Y VALORES POR DEFECTO
# ==========================================
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

APP_PREFIX="${APP_PREFIX:-/data/data/com.diamon.mini/files/usr}"
ABI="${ABI:-64}"
case "$ABI" in
    32) DESTDIR="${DESTDIR:-$HOME/fake_root_32_bit}" ;;
    64) DESTDIR="${DESTDIR:-$HOME/fake_root_64_bit}" ;;
    *)  echo "Error: ABI debe ser 32 o 64 (recibido: $ABI)" >&2; exit 1 ;;
esac
FAKE_USR="$DESTDIR$APP_PREFIX"
TMX_PREFIX="${PREFIX:-/data/data/com.termux/files/usr}"

# Commit de minipro master que usa la app (VERSION = 0.7.4).
MINIPRO_VERSION="${MINIPRO_VERSION:-3e2f4911fa86f72a57ae0ace777342e75da5e7cc}"
JOBS="${JOBS:-$(nproc)}"

# El clang nativo de Termux compila de forma nativa para Android/arm64.
# Para ABI=32 hace falta un toolchain ARMv7 aparte (por ejemplo, el del NDK).
if [ "$ABI" = "32" ]; then
    if [ -z "${CC:-}" ] && [ -z "${TARGET_HOST:-}" ]; then
        echo "Error: el clang nativo de Termux solo compila arm64-v8a." >&2
        echo "Para ABI=32 define un toolchain ARMv7, por ejemplo:" >&2
        echo "  ABI=32 CC=/ruta/armv7a-linux-androideabi24-clang TARGET_HOST=armv7a-linux-androideabi $0" >&2
        echo "No se generará un binario de 32 bits silenciosamente." >&2
        exit 1
    fi
    TARGET_HOST="${TARGET_HOST:-armv7a-linux-androideabi}"
else
    TARGET_HOST="${TARGET_HOST:-aarch64-linux-android}"
fi

export APP_PREFIX ABI DESTDIR FAKE_USR TARGET_HOST
export CC="${CC:-clang}"

# ==========================================
# 1. DEPENDENCIAS
# ==========================================
echo "Instalando dependencias de compilación de minipro..."
if command -v pkg >/dev/null 2>&1; then
    pkg install -y clang make git pkg-config binutils patchelf zlib
fi

for tool in "$CC" make git pkg-config readelf patchelf; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "Error: falta la herramienta '$tool'." >&2
        exit 1
    fi
done

# ==========================================
# 2. DEPENDENCIA: LIBUSB
# ==========================================
LIBUSB_SO="$FAKE_USR/lib/libusb-1.0.so"
LIBUSB_H="$FAKE_USR/include/libusb-1.0/libusb.h"
LIBUSB_PC="$FAKE_USR/lib/pkgconfig/libusb-1.0.pc"

if [ ! -e "$LIBUSB_SO" ] || [ ! -e "$LIBUSB_H" ] || [ ! -e "$LIBUSB_PC" ]; then
    echo "libusb no está instalado en $DESTDIR; compilándolo primero..."
    ABI="$ABI" DESTDIR="$DESTDIR" APP_PREFIX="$APP_PREFIX" \
        "$SCRIPT_DIR/build_libusb_custom_mini.sh"
fi

# ==========================================
# 3. CÓDIGO FUENTE
# ==========================================
echo "Descargando minipro ($MINIPRO_VERSION)..."
rm -rf "$HOME/minipro"
git clone --depth 1 https://gitlab.com/DavidGriffith/minipro.git "$HOME/minipro"
git -C "$HOME/minipro" fetch --depth 1 origin "$MINIPRO_VERSION"
git -C "$HOME/minipro" checkout --detach FETCH_HEAD

cd "$HOME/minipro"

# ==========================================
# 4. CONFIGURACIÓN Y COMPILACIÓN
# ==========================================
echo "Compilando minipro..."

COMMON_CFLAGS="-fPIC -Oz -flto -fstack-protector-strong -D_FORTIFY_SOURCE=2 -I$FAKE_USR/include -I$FAKE_USR/include/libusb-1.0 -I$TMX_PREFIX/include -ffile-prefix-map=$DESTDIR="
COMMON_LDFLAGS="-flto -Wl,-z,max-page-size=16384 -Wl,-z,relro,-z,now -L$FAKE_USR/lib -L$TMX_PREFIX/lib -llog"

export CFLAGS="$COMMON_CFLAGS"
export LDFLAGS="$COMMON_LDFLAGS"
export PKG_CONFIG_PATH="$FAKE_USR/lib/pkgconfig:$TMX_PREFIX/lib/pkgconfig:${PKG_CONFIG_PATH:-}"

# DESTDIR vacío al compilar: SHARE_INSTDIR se incrusta como $APP_PREFIX/share/minipro
# (la ruta real de la app) y no como $DESTDIR$APP_PREFIX/share/minipro.
make -j"$JOBS" \
    PREFIX="$APP_PREFIX" \
    DESTDIR= \
    CC="$CC"

# ==========================================
# 5. INSTALACIÓN Y VERIFICACIÓN
# ==========================================
echo "Instalando en $DESTDIR..."
make install \
    PREFIX="$APP_PREFIX" \
    DESTDIR="$DESTDIR" \
    UDEV_DIR="$APP_PREFIX/lib/udev" \
    COMPLETIONS_DIR="$APP_PREFIX/share/bash-completion/completions"

MINIPRO_BIN="$FAKE_USR/bin/minipro"

# El clang de Termux incrusta un RUNPATH hacia $PREFIX/lib; lo eliminamos para
# que el binario sea portable y use LD_LIBRARY_PATH en Android.
echo "Eliminando RUNPATH de minipro..."
patchelf --remove-rpath "$MINIPRO_BIN"

EXPECTED_CLASS="ELF64"
EXPECTED_MACHINE="AArch64"
if [ "$ABI" = "32" ]; then
    EXPECTED_CLASS="ELF32"
    EXPECTED_MACHINE="ARM"
fi
ELF_HEADER="$(readelf -h "$MINIPRO_BIN")"
if ! grep -q "Class:[[:space:]]*$EXPECTED_CLASS" <<< "$ELF_HEADER" || \
   ! grep -q "Machine:[[:space:]]*$EXPECTED_MACHINE" <<< "$ELF_HEADER"; then
    echo "Error: minipro compilado no coincide con ABI=$ABI ($EXPECTED_CLASS / $EXPECTED_MACHINE)." >&2
    echo "$ELF_HEADER" >&2
    exit 1
fi

echo
echo "=== Compilación de minipro $MINIPRO_VERSION Exitosa ==="
ls -lh "$MINIPRO_BIN"

echo
echo "=== Dependencias dinámicas de minipro ==="
readelf -d "$MINIPRO_BIN" | grep NEEDED || true

echo
echo "=== Alineación 16KB en minipro ==="
readelf -l "$MINIPRO_BIN" | grep LOAD || true

echo
echo "=== Verificación de datos incrustados ==="
if strings "$MINIPRO_BIN" | grep -Fq "$APP_PREFIX/share/minipro"; then
    echo "SHARE_INSTDIR correcto: $APP_PREFIX/share/minipro"
else
    echo "Error: minipro no incrustó $APP_PREFIX/share/minipro." >&2
    exit 1
fi
if strings "$MINIPRO_BIN" | grep -Fq "$DESTDIR$APP_PREFIX"; then
    echo "Error: minipro incrustó la ruta DESTDIR ($DESTDIR$APP_PREFIX)." >&2
    exit 1
fi

echo
echo "=== Verificación de libusb parcheada ==="
if grep -aq 'LIBUSB-HACK' "$LIBUSB_SO"; then
    echo "libusb parcheada presente en $LIBUSB_SO."
else
    echo "Error: $LIBUSB_SO no contiene el parche USB (LIBUSB-HACK)." >&2
    exit 1
fi

echo
echo "=== Verificación de RUNPATH ==="
if readelf -d "$MINIPRO_BIN" | grep -qE 'RPATH|RUNPATH'; then
    echo "Error: minipro conserva RPATH/RUNPATH." >&2
    readelf -d "$MINIPRO_BIN" | grep -E 'RPATH|RUNPATH' >&2
    exit 1
fi
echo "Sin RPATH/RUNPATH."

echo
echo "Versión del binario:"
LD_LIBRARY_PATH="$FAKE_USR/lib:$TMX_PREFIX/lib" "$MINIPRO_BIN" -V 2>&1 | grep -m1 'minipro version' || true
