#!/usr/bin/env bash
# MiniPro 0.7.4 + libusb para Android (NDK r30, páginas de 16 KiB).
set -euo pipefail
root="$(cd "$(dirname "$0")" && pwd)"
export LC_ALL=C
ndk="${ANDROID_NDK_HOME:-${ANDROID_SDK_ROOT:-/tmp/android-sdk}/ndk/30.0.14904198}"
tools="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
prefix=/data/data/com.diamon.mini/files/usr
cache="${NATIVE_BUILD_DIR:-/tmp/mini-ndk-$UID}"
out="${JNI_OUTPUT:-$root/app/src/main/jniLibs}"
mini="${MINIPRO_SRC:-$HOME/minipro_native}"
rev=3e2f4911fa86f72a57ae0ace777342e75da5e7cc
usb=2958bdbadeb37a5476b104d3feab9fb48db7840e
sha=1fdcbd06c5e302880b37644ce95e6dc89fa35ef41433413813121bfb33f08855
abis=(armeabi-v7a arm64-v8a x86 x86_64)
case "${1:-}" in
    --with-riscv64|--all) abis+=(riscv64) ;;
    ''|--play|--without-riscv64) ;;
    *) abis=("$@") ;;
esac
mkdir -p "$out" "$cache"
if ! git -C "$mini" cat-file -e "$rev^{commit}" 2>/dev/null; then
    mini="$cache/minipro"
    git init -q "$mini"
    git -C "$mini" cat-file -e "$rev^{commit}" 2>/dev/null ||
        git -C "$mini" fetch --depth 1 https://gitlab.com/DavidGriffith/minipro.git "$rev"
fi
if [[ -z "${LIBUSB_CACHE:-}" ]]; then
    if [[ ! -f "$cache/$usb.tar.gz" ]]; then
        curl -fLsS --retry 3 "https://codeload.github.com/libusb/libusb/tar.gz/$usb" -o "$cache/$usb.part"
        echo "$sha  $cache/$usb.part" | sha256sum -c -
        mv "$cache/$usb.part" "$cache/$usb.tar.gz"
    fi
    echo "$sha  $cache/$usb.tar.gz" | sha256sum -c -
fi

build_abi() (
    abi="$1"
    case "$abi" in
        arm64-v8a) target=aarch64-linux-android24 ;;
        armeabi-v7a) target=armv7a-linux-androideabi24 ;;
        x86) target=i686-linux-android24 ;;
        x86_64) target=x86_64-linux-android24 ;;
        riscv64) target=riscv64-linux-android36 ;;
        *) echo "ABI desconocida: $abi" >&2; exit 2 ;;
    esac
    cc="$tools/$target-clang"
    work="$(mktemp -d "$cache/$abi.XXXXXX")"
    trap 'rm -rf "$work"' EXIT
    lib="$work/lib"
    inc="$work/include/libusb-1.0"
    mkdir -p "$work/mini" "$work/usb" "$lib" "$inc" "$work/$abi"
    flags="-Oz -fPIC -ffile-prefix-map=$work=. -fstack-protector-strong -D_FORTIFY_SOURCE=2"
    ldflags="-Wl,-z,max-page-size=16384,-z,relro,-z,now,--build-id=sha1"
    if [[ -n "${LIBUSB_CACHE:-}" ]]; then
        cp "$LIBUSB_CACHE/libusb.h" "$inc/"
        cp "$LIBUSB_CACHE/$abi/libusb_1_0.so" "$lib/libusb-1.0.so"
    else
        tar xf "$cache/$usb.tar.gz" --strip-components=1 -C "$work/usb"
        cd "$work/usb/libusb"
        python3 "$root/tools/ndk/patch_libusb.py"
        sh ../build-aux/gen-describe.sh .. version_describe.h
        cp libusb.h "$inc/"
        "$cc" $flags -fvisibility=hidden -pthread -shared -I../android -I. -Ios \
            core.c descriptor.c hotplug.c io.c sync.c strerror.c \
            os/{linux_usbfs,events_posix,threads_posix,linux_netlink}.c \
            $ldflags -llog -Wl,-soname,libusb-1.0.so,-z,defs -o "$lib/libusb-1.0.so"
    fi
    git -C "$mini" archive "$rev" | tar xf - -C "$work/mini"
    cd "$work/mini"
    # Anular pkg-config del host y usar las cabeceras de zlib del sysroot.
    export PKG_CONFIG_LIBDIR="$work" PKG_CONFIG_PATH=
    make -j"${JOBS:-$(nproc)}" minipro PREFIX="$prefix" DESTDIR= CC="$cc" GIT_HASH="$rev" \
        libusb_CFLAGS="-I$inc -I$work/include" libusb_LIBS="-L$lib -lusb-1.0" \
        zlib_CFLAGS= zlib_LIBS=-lz CFLAGS="$flags -fPIE" LDFLAGS="$ldflags -pie"
    install -m755 minipro "$work/$abi/libminipro_bin.so"
    install -m755 "$lib/libusb-1.0.so" "$work/$abi/libusb_1_0.so"
    "$tools/llvm-strip" --strip-unneeded "$work/$abi/"*.so
    python3 "$root/tools/ndk/check_elf.py" "$work/$abi"
    mkdir -p "$out/$abi"
    install -m755 "$work/$abi/"*.so "$out/$abi/"
)
for abi in "${abis[@]}"; do build_abi "$abi"; done
