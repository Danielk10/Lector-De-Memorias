# MiniPro y libusb para Android

La aplicación `com.diamon.mini` ejecuta MiniPro en el dispositivo. El motor se compila en Linux x86_64 con Android NDK r30, revisión `30.0.14904198`. El SDK y CMake se instalan con `bash setup-sdk.sh`. Para reconstruir los binarios también se necesitan Bash, Git, curl, tar, Python 3, Make, pkg-config y binutils.

| ABI | Clang del NDK | Google Play | GitHub |
| --- | --- | --- | --- |
| armeabi-v7a | armv7a-linux-androideabi24 | Sí | Sí |
| arm64-v8a | aarch64-linux-android24 | Sí | Sí |
| x86 | i686-linux-android24 | Sí | Sí |
| x86_64 | x86_64-linux-android24 | Sí | Sí |
| riscv64 | riscv64-linux-android36 | No | Experimental |

## Recompilar

```bash
bash build_all_engines_android.sh                  # Cuatro ABI
bash build_all_engines_android.sh --with-riscv64   # Cinco ABI
bash build_all_engines_android.sh x86_64 riscv64   # Selección manual
python3 tools/ndk/check_elf.py app/src/main/jniLibs
```

La receta fija MiniPro 0.7.4 en `3e2f4911fa86f72a57ae0ace777342e75da5e7cc` y libusb en `2958bdbadeb37a5476b104d3feab9fb48db7840e`. Verifica el SHA-256 de la descarga de libusb y aplica [el parche de Android](tools/ndk/patch_libusb.py) dentro de una copia temporal. Las variables `MINIPRO_SRC`, `NATIVE_BUILD_DIR`, `JNI_OUTPUT`, `ANDROID_NDK_HOME` y `JOBS` permiten elegir la copia Git, la caché, la salida, el NDK y el paralelismo. Para una compilación sin red, `LIBUSB_CACHE` admite un directorio con `libusb.h` y `<abi>/libusb_1_0.so` ya parcheado. La versión 2.3.8 reutiliza los binarios de libusb de Flash EEPROM Tool y su mismo parche.

## Archivos que usa la aplicación

| Archivo | Uso |
| --- | --- |
| `libminipro_bin.so` | Ejecutable PIE con directorio de datos `/data/data/com.diamon.mini/files/usr/share/minipro`. |
| `libusb_1_0.so` | Biblioteca con SONAME `libusb-1.0.so`. AssetHelper crea el enlace correspondiente en `usr/lib`. |
| `libmini.so` | Puente JNI compilado por CMake. Pasa el descriptor autorizado por Android al proceso hijo en `ANDROID_USB_FD`. |
| `libz.so` | Biblioteca del sistema Android. |
| `infoic.xml`, `logicic.xml` | Catálogos de dispositivos compartidos por todas las ABI en `assets`. |

El [parche USB](REPORTE_PARCHE_LIBUSB_ANDROID.md) permite que libusb abra el dispositivo mediante `libusb_wrap_sys_device` y consulte sus descriptores. CMake también compila el contador compartido de [AndroidX DataStore](app/src/main/cpp/third_party/datastore/README.md) en RISC-V. Los segmentos de carga de los binarios propios están alineados a 16 KiB.

## Firmar y verificar

Con el keystore configurado en `keystore.properties` o en las variables `SIGNING_*`, ejecuta `bash tools/build_distributions.sh`. El script guarda primero el APK y el AAB de GitHub y después construye el AAB de Play con `-PincludeRiscv=false`. Las salidas independientes quedan en `/tmp/mini/distributions`. Se excluye la variante demo.

```bash
python3 tools/ndk/check_elf.py /tmp/mini/distributions/github-5abi.apk
python3 tools/ndk/check_elf.py /tmp/mini/distributions/github-5abi.aab
python3 tools/ndk/check_elf.py --without-riscv /tmp/mini/distributions/play-4abi.aab
```

Para las pruebas de lectura con EEPROM y SPI utiliza el [emulador Linux](EMULADOR_LOCAL.md). La prueba del flujo OTG requiere un dispositivo Android y un programador físico.
