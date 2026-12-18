# Instrucciones de Compilación y Reglas del Proyecto

Este documento describe cómo instalar el SDK de Android, compilar el proyecto **Lector-De-Memorias** (EEPROM Flasher - `com.diamon.mini`) y las normas para lanzamientos de versión.

**Versión actual:** `2.3.7` (`versionCode 21`).

## 1. Instalación del SDK

El SDK de Android necesario para compilar este proyecto se instala automáticamente ejecutando el script proporcionado:

```bash
bash setup-sdk.sh
```

- **Ubicación del SDK:** Todas las descargas y herramientas del SDK (incluyendo NDK 30, CMake 4.1.2, Build-Tools 37 y plataformas) se instalan temporalmente en el directorio `/tmp/android-sdk`.
- **Configuración de Gradle:** El script genera automáticamente el archivo `local.properties` apuntando a `sdk.dir=/tmp/android-sdk`.

## 2. Compilación y Firma

El proyecto utiliza Gradle para compilar tanto versiones de depuración como de producción (firmadas mediante `keystore.properties` o variables de entorno con `firma_eeprom_flasher.jks`):

* **Compilar APK de Depuración:**
  ```bash
  ./gradlew assembleDebug
  ```
* **Ejecutar pruebas unitarias:**
  ```bash
  ./gradlew testDebugUnitTest
  ```
* **Compilar APK de Producción (Release):**
  ```bash
  ./gradlew assembleRelease
  ```
* **Compilar APK de demostración (solo para grabar el video de la notificación, sin hardware):**
  ```bash
  ./gradlew assembleDemo
  ```
  La emulación de chip/programador vive exclusivamente en `app/src/demo/java/com/diamon/mini/core/ChipEmulation.java`; las variantes `release` y `debug` compilan el stub de `app/src/*/java/com/diamon/mini/core/ChipEmulation.java` y no incluyen ninguna emulación.
* **Compilar Android App Bundle (AAB para Google Play):**
  ```bash
  ./gradlew bundleRelease
  ```

## 2.1 Terminal y servicio en primer plano

- La terminal (`TerminalExecutor`) trabaja en el espacio de trabajo privado (`~` = `filesDir`) con comandos de archivos, shell de Android, tuberías/redirecciones, historial y atajos nativos de `minipro`.
- La terminal también expone las herramientas de la app: `vault`, `integrity` y `report` (Pro, con `handleProFeature`), `hex`, `diff` y `pro`.
- Las operaciones nativas de `minipro` usan `MiniproOperationService` (servicio en primer plano con notificación persistente) y solicitan `POST_NOTIFICATIONS` en Android 13+.
- El permiso y el contrato del servicio están documentados en `politicasdeprivacidad.html` y `terminos-servicio-eeprom-flasher.html`.

## 3. Ubicación de Archivos de Salida

Para mantener limpio el árbol de trabajo del proyecto y no saturar el almacenamiento de `/home`, la carpeta de construcción (`buildDirectory`) está redirigida en `app/build.gradle` a `/tmp/mini`:

* **APK Release:** `/tmp/mini/outputs/apk/release/app-release.apk`
* **Bundle Release (AAB):** `/tmp/mini/outputs/bundle/release/app-release.aab`
* **APK Demo (emulación):** `/tmp/mini/outputs/apk/demo/app-demo.apk`

La firma de producción usa `keystore.properties` con `firma_eeprom_flasher.jks` en el home (alias `minipro`). La variante `demo` comparte firma para pruebas locales, pero **nunca debe subirse a Google Play ni a GitHub Releases**.

## 3.1 Recompilación de binarios nativos (minipro y libusb)

En Termux (arm64-v8a) los binarios nativos se reconstruyen con:

```bash
./build_libusb_custom_mini.sh
./build_minipro_custom.sh
```

- `build_minipro_custom.sh` compila libusb automáticamente si falta en el `fake_root`.
- Versiones fijadas: libusb `2958bdba` (1.0.30) y minipro `3e2f4911` (0.7.4).
- El parche USB está integrado en `build_libusb_custom_mini.sh`.
- Los scripts eliminan `RUNPATH` con `patchelf` y verifican la alineación de 16 KB.
- Variables configurables: `ABI` (`64` por defecto), `DESTDIR`, `APP_PREFIX`, `JOBS`.
- Para `ABI=32` se requiere un toolchain ARMv7 externo (por ejemplo, del NDK) indicado con `CC` y `TARGET_HOST`.

## 3.2 Versión actual y notas de versión

- Versión actual: `2.3.7` (`versionCode 21`), notas en `RELEASE_NOTES_v2.3.7.md`.
- Política de privacidad y términos actualizados a `2.3.7` en el sitio web (`politicasdeprivacidad.html` y `terminos-servicio-eeprom-flasher.html`).
- El release de GitHub `v2.3.7` solo adjunta APK/AAB de producción sin demo.

## 4. Notas de Versión para Google Play (Bilingüe Obligatorio)

Siempre que se prepare un lanzamiento o se suba una actualización a **Google Play**, es obligatorio generar y proporcionar al usuario las notas de versión estructuradas tanto en **Inglés** (`en-US`) como en **Español** (`es-419` / `es-ES`), usando viñetas concisas (`- Elemento`) compatibles con el límite de caracteres de Google Play Console para validar la nota antes de su publicación.

## 5. Publicación Automática en Google Play

El proyecto incluye el script `upload_play_store.py` para automatizar la subida y publicación del Android App Bundle (`.aab`) a la pista de producción (o pruebas) de Google Play Store utilizando la Service Account oficial:

```bash
python3 upload_play_store.py \
  --track production \
  --status draft \
  --release_notes "<Notas en español (- Viñetas)>" \
  --release_notes_en "<Notas en inglés (- Bullets)>"
```

Usa `--dry-run` para validar el AAB y las notas sin confirmar el edit. Con `--status draft` se conserva la release publicada actual en la track y se crea un borrador nuevo (por ejemplo, `Release 21` encima de `Release 20`).

## 6. Emulador Local de PC y Pruebas de Hardware Virtual (TL866II+)

El proyecto cuenta con un entorno de simulación dinámico sobre `socketpair` que permite compilar y probar **minipro (v0.7.4)** y **libusb** directamente en una PC Linux x86_64 sin necesidad de conectar hardware físico ni requerir un dispositivo Android real.

### A. Ejecución del ciclo automatizado completo
El script [`emulador_minipro.sh`](emulador_minipro/emulador_minipro.sh) compila libusb con el parche de sockets, compila minipro con `RPATH` incrustado, compila el emulador en C++ y ejecuta pruebas de lectura de EEPROM y SPI Flash:

```bash
cd ~/emulador_minipro
./emulador_minipro.sh
```

### B. Ejecución directa de pruebas individuales
Gracias a que el binario de minipro en [`~/native_test_root/bin/minipro`](file:///home/danielpdiamon/native_test_root/bin/minipro) está enlazado con `RPATH` hacia [`~/native_test_root/lib`](file:///home/danielpdiamon/native_test_root/lib), **no se requiere configurar `LD_LIBRARY_PATH`**.

* **Lectura de chip EEPROM (`AT24C02C`):**
  ```bash
  ~/native_test_root/bin/emulador_minipro --fill count ~/native_test_root/bin/minipro -p "AT24C02C" -r read_eeprom.bin
  ```

* **Escritura y verificación de EEPROM (`Verification OK`):**
  ```bash
  ~/native_test_root/bin/emulador_minipro --save memory_out.bin ~/native_test_root/bin/minipro -p "AT24C02C" -w file_to_write.bin
  ```

* **Lectura de chip SPI Flash (`W25Q80BV` - 1MB):**
  ```bash
  ~/native_test_root/bin/emulador_minipro --flash mock_spi.bin ~/native_test_root/bin/minipro -p "W25Q80BV" -r read_spi.bin
  ```


