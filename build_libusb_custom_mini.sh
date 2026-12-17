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

# Commit de master que usa la app: sigue reportando 1.0.30 (nano 12037), pero
# incluye los commits posteriores a la etiqueta v1.0.30. El parche usa
# DEVICE_CTX(dev), que existe tanto en la etiqueta como en master (donde es
# alias de usbi_device_ctx).
LIBUSB_VERSION="${LIBUSB_VERSION:-2958bdbadeb37a5476b104d3feab9fb48db7840e}"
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
export CXX="${CXX:-clang++}"

# ==========================================
# 1. DEPENDENCIAS
# ==========================================
echo "Instalando dependencias de compilación de libusb..."
if command -v pkg >/dev/null 2>&1; then
    pkg install -y clang make git autoconf automake libtool pkg-config python binutils patchelf
fi

for tool in "$CC" make git autoconf automake libtool pkg-config python3 patchelf; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "Error: falta la herramienta '$tool'." >&2
        exit 1
    fi
done

# ==========================================
# 2. CÓDIGO FUENTE
# ==========================================
echo "Descargando libusb master ($LIBUSB_VERSION)..."
rm -rf "$HOME/libusb"
git clone --depth 1 https://github.com/libusb/libusb.git "$HOME/libusb"
git -C "$HOME/libusb" fetch --depth 1 origin "$LIBUSB_VERSION"
git -C "$HOME/libusb" checkout --detach FETCH_HEAD

echo "Aplicando parche USB para Android..."
(
    cd "$HOME/libusb/libusb"
    python3 - << 'PY_PATCH_EOF'
import os

# Este parche funciona con libusb v1.0.30 y con versiones master posteriores
# a agosto de 2026. En v1.0.30 el contexto se obtiene con DEVICE_CTX(dev);
# en master renombraron la función a usbi_device_ctx() pero mantuvieron
# DEVICE_CTX como alias, así que DEVICE_CTX(dev) es el punto común.

def run_patch():
    # ----------------------------------------
    # A) PARCHE PARA CORE.C (Gestión de la conexión)
    # ----------------------------------------
    core_path = 'core.c'
    if os.path.exists(core_path):
        with open(core_path, 'r') as f:
            lines = f.readlines()

        for i, line in enumerate(lines):
            if '#include <stdio.h>' in line:
                lines.insert(i + 1, '#include <stdlib.h>\n#include <stdint.h>\n')
                break

        for i, line in enumerate(lines):
            if 'r = usbi_backend.init(_ctx);' in line:
                for j in range(i, i + 10):
                    if 'if (r) {' in lines[j] or 'if (r)' in lines[j]:
                        lines[j] = '\t\t\tif (r) { r = 0; /* HACK para Android: Ignorar fallo netlink */ }\n\t\t\tif (0)\n'
                        break
                break

        for i, line in enumerate(lines):
            if 'ssize_t API_EXPORTED libusb_get_device_list' in line:
                for j in range(i, i + 20):
                    if 'ssize_t i, len' in lines[j]:
                        lines[j+1:j+1] = [
                            '\n\tchar *f1 = getenv("ANDROID_USB_FD");\n',
                            '\tif (!f1) {\n',
                            '\t\t*list = calloc(1, sizeof(void*));\n',
                            '\t\treturn 0;\n',
                            '\t}\n',
                            '\tfprintf(stderr, "[LIBUSB-HACK] Creando dispositivo emulado en la lista\\n");\n',
                            '\tret = calloc(2, sizeof(void*));\n',
                            '\tstruct libusb_device *d = usbi_alloc_device(usbi_get_context(ctx), 0);\n',
                            '\tret[0] = d; ret[1] = NULL; *list = ret;\n',
                            '\tif (discdevs) discovered_devs_free(discdevs);\n',
                            '\treturn 1;\n'
                        ]
                        break
                break

        for i, line in enumerate(lines):
            if 'int API_EXPORTED libusb_open(' in line:
                for j in range(i, i + 20):
                    if 'int r;' in lines[j]:
                        lines[j+1:j+1] = [
                            '\n\tchar *f2 = getenv("ANDROID_USB_FD");\n',
                            '\tif (f2) {\n',
                            '\t\tfprintf(stderr, "[LIBUSB-HACK] libusb_open llamado! Envolviendo FD %s\\n", f2);\n',
                            '\t\tint fd = atoi(f2);\n',
                            '\t\treturn libusb_wrap_sys_device(ctx, (intptr_t)fd, dev_handle);\n',
                            '\t}\n'
                        ]
                        break
                break

        for i, line in enumerate(lines):
            if 'int API_EXPORTED libusb_get_configuration(' in line:
                for j in range(i, i + 10):
                    if '{' in lines[j]:
                        lines.insert(j + 1, '\tif (getenv("ANDROID_USB_FD")) {\n\t\tif (config) *config = 1;\n\t\treturn 0;\n\t}\n')
                        break
                break

        with open(core_path, 'w') as f:
            f.writelines(lines)

    desc_path = 'descriptor.c'
    if os.path.exists(desc_path):
        with open(desc_path, 'r') as f: lines = f.readlines()
        for i, line in enumerate(lines):
            if '#include <stdio.h>' in line or '#include <string.h>' in line:
                lines.insert(i + 1, '#include <stdio.h>\n#include <stdlib.h>\n#include <unistd.h>\n#include <errno.h>\n#include <string.h>\n#include <sys/ioctl.h>\n#include <linux/usbdevice_fs.h>\n')
                break

        for i, line in enumerate(lines):
            if 'int API_EXPORTED libusb_get_device_descriptor(' in line:
                for j in range(i, i + 15):
                    if '{' in lines[j]:
                        lines[j+1:j+1] = [
                            '\n\tchar *f_fd = getenv("ANDROID_USB_FD");\n',
                            '\tif (f_fd) {\n',
                            '\t\tstatic unsigned char cached_desc[18];\n',
                            '\t\tstatic int has_cached_desc = 0;\n',
                            '\t\tint fd = atoi(f_fd);\n',
                            '\t\tunsigned char buf[18];\n',
                            '\t\tif (!has_cached_desc) {\n',
                            '\t\t\tfprintf(stderr, "[LIBUSB-HACK] Obteniendo Descriptor por ioctl (FD %d)... ", fd);\n',
                            '\t\t\tstruct usbdevfs_ctrltransfer ctrl;\n',
                            '\t\t\tmemset(&ctrl, 0, sizeof(ctrl));\n',
                            '\t\t\tctrl.bRequestType = 0x80;\n',
                            '\t\t\tctrl.bRequest = 0x06;\n',
                            '\t\t\tctrl.wValue = 0x0100;\n',
                            '\t\t\tctrl.wIndex = 0;\n',
                            '\t\t\tctrl.wLength = 18;\n',
                            '\t\t\tctrl.timeout = 1000;\n',
                            '\t\t\tctrl.data = buf;\n',
                            '\t\t\tint res = ioctl(fd, USBDEVFS_CONTROL, &ctrl);\n',
                            '\t\t\tif (res == 18) {\n',
                            '\t\t\t\tmemcpy(cached_desc, buf, 18);\n',
                            '\t\t\t\thas_cached_desc = 1;\n',
                            '\t\t\t} else {\n',
                            '\t\t\t\tfprintf(stderr, "FALLO IOCTL! (res=%d, errno=%d: %s)\\n", res, errno, strerror(errno));\n',
                            '\t\t\t\treturn -1;\n',
                            '\t\t\t}\n',
                            '\t\t}\n',
                            '\t\tmemcpy(buf, cached_desc, 18);\n',
                            '\t\tdesc->bLength = buf[0];\n',
                            '\t\tdesc->bDescriptorType = buf[1];\n',
                            '\t\tdesc->bcdUSB = (buf[3] << 8) | buf[2];\n',
                            '\t\tdesc->bDeviceClass = buf[4];\n',
                            '\t\tdesc->bDeviceSubClass = buf[5];\n',
                            '\t\tdesc->bDeviceProtocol = buf[6];\n',
                            '\t\tdesc->bMaxPacketSize0 = buf[7];\n',
                            '\t\tdesc->idVendor = (buf[9] << 8) | buf[8];\n',
                            '\t\tdesc->idProduct = (buf[11] << 8) | buf[10];\n',
                            '\t\tdesc->bcdDevice = (buf[13] << 8) | buf[12];\n',
                            '\t\tdesc->iManufacturer = buf[14];\n',
                            '\t\tdesc->iProduct = buf[15];\n',
                            '\t\tdesc->iSerialNumber = buf[16];\n',
                            '\t\tdesc->bNumConfigurations = buf[17];\n',
                            '\t\tif (dev) memcpy(&dev->device_descriptor, desc, sizeof(struct libusb_device_descriptor));\n',
                            '\t\tfprintf(stderr, "[LIBUSB-HACK] EXITO (Desde Caché)! VID=%04x PID=%04x\\n", desc->idVendor, desc->idProduct);\n',
                            '\t\treturn 0;\n',
                            '\t}\n'
                        ]
                        break
                break

        for i, line in enumerate(lines):
            if 'int API_EXPORTED libusb_get_config_descriptor(' in line:
                for j in range(i, i + 10):
                    if '{' in lines[j]:
                        lines[j+1:j+1] = [
                            '\n\tchar *f_fd = getenv("ANDROID_USB_FD");\n',
                            '\tif (f_fd) {\n',
                            '\t\tstatic unsigned char cached_config[1024];\n',
                            '\t\tstatic int cached_config_len = 0;\n',
                            '\t\tint fd = atoi(f_fd);\n',
                            '\t\tif (cached_config_len == 0) {\n',
                            '\t\t\tfprintf(stderr, "[LIBUSB-HACK] Obteniendo Config Descriptor por ioctl (FD %d)... ", fd);\n',
                            '\t\t\tunsigned char header[9];\n',
                            '\t\t\tstruct usbdevfs_ctrltransfer ctrl;\n',
                            '\t\t\tmemset(&ctrl, 0, sizeof(ctrl));\n',
                            '\t\t\tctrl.bRequestType = 0x80;\n',
                            '\t\t\tctrl.bRequest = 0x06;\n',
                            '\t\t\tctrl.wValue = (uint16_t)((0x02 << 8) | config_index);\n',
                            '\t\t\tctrl.wIndex = 0;\n',
                            '\t\t\tctrl.wLength = 9;\n',
                            '\t\t\tctrl.timeout = 1000;\n',
                            '\t\t\tctrl.data = header;\n',
                            '\t\t\tint res = ioctl(fd, USBDEVFS_CONTROL, &ctrl);\n',
                            '\t\t\tif (res >= 4) {\n',
                            '\t\t\t\tuint16_t total_len = (uint16_t)(header[2] | (header[3] << 8));\n',
                            '\t\t\t\tif (total_len > sizeof(cached_config)) total_len = sizeof(cached_config);\n',
                            '\t\t\t\tctrl.wLength = total_len;\n',
                            '\t\t\t\tctrl.data = cached_config;\n',
                            '\t\t\t\tres = ioctl(fd, USBDEVFS_CONTROL, &ctrl);\n',
                            '\t\t\t\tif (res >= 9) {\n',
                            '\t\t\t\t\tcached_config_len = res;\n',
                            '\t\t\t\t\tfprintf(stderr, "EXITO! (%d bytes)\\n", res);\n',
                            '\t\t\t\t} else {\n',
                            '\t\t\t\t\tfprintf(stderr, "FALLO leyendo config completo (res=%d, errno=%d)\\n", res, errno);\n',
                            '\t\t\t\t\treturn -1;\n',
                            '\t\t\t\t}\n',
                            '\t\t\t} else {\n',
                            '\t\t\t\tfprintf(stderr, "FALLO leyendo cabecera config (res=%d, errno=%d)\\n", res, errno);\n',
                            '\t\t\t\treturn -1;\n',
                            '\t\t\t}\n',
                            '\t\t}\n',
                            '\t\tfprintf(stderr, "[LIBUSB-HACK] Config Descriptor entregado (%d bytes)\\n", cached_config_len);\n',
                            '\t\treturn raw_desc_to_config(DEVICE_CTX(dev), cached_config, cached_config_len, config);\n',
                            '\t}\n'
                        ]
                        break
                break

        for i, line in enumerate(lines):
            if 'int API_EXPORTED libusb_get_active_config_descriptor(' in line:
                for j in range(i, i + 10):
                    if '{' in lines[j]:
                        lines[j+1:j+1] = [
                            '\n\tif (getenv("ANDROID_USB_FD")) return libusb_get_config_descriptor(dev, 0, config);\n'
                        ]
                        break
                break

        for i, line in enumerate(lines):
            if 'int API_EXPORTED libusb_get_config_descriptor_by_value(' in line:
                for j in range(i, i + 10):
                    if '{' in lines[j]:
                        lines[j+1:j+1] = [
                            '\n\tif (getenv("ANDROID_USB_FD")) return libusb_get_config_descriptor(dev, 0, config);\n'
                        ]
                        break
                break

        with open(desc_path, 'w') as f:
            f.writelines(lines)

    linux_usbfs_path = 'os/linux_usbfs.c'
    if os.path.exists(linux_usbfs_path):
        with open(linux_usbfs_path, 'r') as f: lines = f.readlines()
        for i, line in enumerate(lines):
            if 'assert(init_count != 0);' in line:
                lines[i] = '\tif (init_count == 0) return;\n'
        with open(linux_usbfs_path, 'w') as f: f.writelines(lines)

if __name__ == "__main__":
    run_patch()
PY_PATCH_EOF
)

# ==========================================
# 3. CONFIGURACIÓN Y COMPILACIÓN
# ==========================================
echo "Configurando y compilando libusb..."
cd "$HOME/libusb"

COMMON_CFLAGS="-fPIC -Oz -flto -fstack-protector-strong -D_FORTIFY_SOURCE=2 -ffile-prefix-map=$DESTDIR="
COMMON_LDFLAGS="-flto -Wl,-z,max-page-size=16384 -Wl,-z,relro,-z,now"

NOCONFIGURE=1 ./autogen.sh
./configure \
    --prefix="$APP_PREFIX" \
    --host="$TARGET_HOST" \
    --disable-udev \
    --enable-shared \
    --enable-static \
    --enable-system-log \
    CC="$CC" \
    CFLAGS="$COMMON_CFLAGS" \
    LDFLAGS="$COMMON_LDFLAGS"

make -j"$JOBS"

# ==========================================
# 4. INSTALACIÓN Y VERIFICACIÓN
# ==========================================
echo "Limpiando instalación anterior de libusb en $DESTDIR..."
rm -f "$FAKE_USR"/lib/libusb-1.0.so* "$FAKE_USR"/lib/libusb-1.0.a "$FAKE_USR"/lib/libusb-1.0.la
rm -f "$FAKE_USR"/lib/pkgconfig/libusb-1.0.pc
rm -rf "$FAKE_USR/include/libusb-1.0"

echo "Instalando en $DESTDIR..."
make install DESTDIR="$DESTDIR"

LIBUSB_SO="$FAKE_USR/lib/libusb-1.0.so"

# El clang de Termux incrusta un RUNPATH hacia $PREFIX/lib; lo eliminamos para
# que el binario sea portable y use LD_LIBRARY_PATH en Android.
echo "Eliminando RUNPATH de libusb..."
patchelf --remove-rpath "$LIBUSB_SO"

EXPECTED_CLASS="ELF64"
EXPECTED_MACHINE="AArch64"
if [ "$ABI" = "32" ]; then
    EXPECTED_CLASS="ELF32"
    EXPECTED_MACHINE="ARM"
fi
ELF_HEADER="$(readelf -h "$LIBUSB_SO")"
if ! grep -q "Class:[[:space:]]*$EXPECTED_CLASS" <<< "$ELF_HEADER" || \
   ! grep -q "Machine:[[:space:]]*$EXPECTED_MACHINE" <<< "$ELF_HEADER"; then
    echo "Error: libusb compilado no coincide con ABI=$ABI ($EXPECTED_CLASS / $EXPECTED_MACHINE)." >&2
    echo "$ELF_HEADER" >&2
    exit 1
fi

echo
echo "=== Compilación de libusb $LIBUSB_VERSION Exitosa ==="
ls -lh "$LIBUSB_SO"

echo
echo "=== Dependencias dinámicas ==="
readelf -d "$LIBUSB_SO" | grep NEEDED || true

echo
echo "=== Alineación 16KB ==="
readelf -l "$LIBUSB_SO" | grep LOAD || true

echo
echo "=== Verificación del parche USB ==="
if grep -aq 'LIBUSB-HACK' "$LIBUSB_SO"; then
    echo "Parche USB presente."
else
    echo "Error: el parche USB no está en la librería." >&2
    exit 1
fi

echo
echo "=== Verificación de RUNPATH ==="
if readelf -d "$LIBUSB_SO" | grep -qE 'RPATH|RUNPATH'; then
    echo "Error: libusb conserva RPATH/RUNPATH." >&2
    readelf -d "$LIBUSB_SO" | grep -E 'RPATH|RUNPATH' >&2
    exit 1
fi
echo "Sin RPATH/RUNPATH."
