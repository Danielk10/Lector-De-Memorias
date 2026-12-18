# EEPROM Flasher v2.3.7 (versionCode 21) — terminal interactiva, servicio en primer plano y carpeta de trabajo

Fecha / Date: 18 de diciembre de 2026 / December 18, 2026

## Español (es-419 / es-ES)

### Cambios principales

- **Terminal interactiva adaptada a minipro:**
  - Comandos de archivos en sandbox (`ls`, `cd`, `pwd`, `cat`, `touch`, `mkdir`, `cp`, `mv`, `rm`, `echo`, `clear`, `history`, `help`), herramientas del shell de Android, tuberías y redirecciones.
  - Comandos nativos de `minipro` y atajos `read`, `write`, `verify`, `erase`, `probe`, `chip` y `programmer`.
  - Historial, portapapeles, cursor, tabulador, abortar, limpiar y panel de controles plegable; la caja de entrada permanece visible al abrir el teclado.
  - Rechazo de comandos interactivos/TUI y entrada estándar redirigida a `/dev/null` para evitar bloqueos.
  - Todas las cadenas de la terminal están en recursos con traducción inglés/español.
- **Herramientas Pro desde la terminal:** `vault`, `integrity` y `report` (con bloqueo Pro y desbloqueo inmediato tras compra permanente o pase de video), además de `hex`, `diff` y `pro`. Las operaciones básicas y las opciones nativas de minipro como `-P/--protect` y `-u/--unprotect` siguen siendo libres.
- **Servicio en primer plano:** notificación persistente durante lectura, escritura, verificación, borrado y autodetección de `minipro`; permiso `POST_NOTIFICATIONS` solicitado en Android 13+.
- **Carpeta de trabajo:** la ruta elegida se guarda y se usa como ubicación inicial al cargar y guardar ROMs, con respaldo para dispositivos sin gestor SAF.
- **Menú limpio:** se quitaron los iconos/emojis de los ítems del menú; la estrella blanca del acceso Pro se conserva en la barra superior.
- **Binarios nativos:** `minipro`, `libusb` y `libz` actualizados para arm64/armv7, sin `RPATH/RUNPATH`, con cabecera `libusb.h` sincronizada.
- **Versión:** `versionCode 21`, `versionName 2.3.7`.

### Validación

- 30 pruebas unitarias superadas (0 fallos).
- Validación local con minipro 0.7.4 real y libusb parcheada: lectura/escritura/verificación, sondeo T48 y lectura SPI.
- `assembleRelease` y `bundleRelease` firmados; `lintVital` correcto.

## English (en-US)

### Highlights

- **Interactive terminal adapted to minipro:**
  - Sandboxed file commands (`ls`, `cd`, `pwd`, `cat`, `touch`, `mkdir`, `cp`, `mv`, `rm`, `echo`, `clear`, `history`, `help`), Android shell tools, pipes and redirections.
  - Native `minipro` commands and shortcuts `read`, `write`, `verify`, `erase`, `probe`, `chip` and `programmer`.
  - History, clipboard, cursor, tab, abort, clear and collapsible controls panel; the input box stays visible when the keyboard opens.
  - Interactive/TUI commands are rejected and stdin is redirected to `/dev/null` to prevent hangs.
  - All terminal strings are in English/Spanish resources.
- **Pro tools from the terminal:** `vault`, `integrity` and `report` (Pro-gated with immediate unlock after lifetime purchase or rewarded video pass), plus `hex`, `diff` and `pro`. Core operations and native minipro flags such as `-P/--protect` and `-u/--unprotect` remain free.
- **Foreground service:** persistent notification during minipro read, write, verify, erase and autodetect operations; `POST_NOTIFICATIONS` requested on Android 13+.
- **Working folder:** selected path is persisted and used as initial location for loading and saving ROMs, with a fallback for devices without a SAF file manager.
- **Cleaner menu:** icons/emojis removed from menu items; the white star for Pro access is kept in the top bar.
- **Native binaries:** `minipro`, `libusb` and `libz` refreshed for arm64/armv7, without `RPATH/RUNPATH`, with synchronized `libusb.h` header.
- **Version:** `versionCode 21`, `versionName 2.3.7`.

### Validation

- 30 unit tests passed (0 failures).
- Local validation with real minipro 0.7.4 and patched libusb: read/write/verify, T48 probe and SPI read.
- Signed `assembleRelease` and `bundleRelease`; `lintVital` clean.
