<div align="center">

# EEPROM Flasher

### Programador de Memorias EEPROM, Flash y Microcontroladores para Android

[![Android](https://img.shields.io/badge/Android-24%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Architecture](https://img.shields.io/badge/Arch-ARM%20%7C%20x86%20%7C%20RISC--V-FF6F00?logo=arm&logoColor=white)](https://developer.android.com/ndk/guides/abis)
[![License](https://img.shields.io/badge/License-GPLv3-blue.svg?logo=gnu&logoColor=white)](LICENSE)
[![NDK](https://img.shields.io/badge/NDK-30-4285F4?logo=android&logoColor=white)](https://developer.android.com/ndk)
[![CMake](https://img.shields.io/badge/CMake-4.1.2-064F8C?logo=cmake&logoColor=white)](https://cmake.org)
[![USB](https://img.shields.io/badge/USB-Host%20API-FF4081?logo=usb&logoColor=white)](https://developer.android.com/guide/topics/connectivity/usb/host)
[![minipro](https://img.shields.io/badge/Motor-minipro-orange?logo=gnubash&logoColor=white)](https://gitlab.com/DavidGriffith/minipro)
[![Buy Me A Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-ffdd00?style=flat-square&logo=buy-me-a-coffee&logoColor=black)](https://buymeacoffee.com/danielpdiai)
[![Ko-fi](https://img.shields.io/badge/Ko--fi-F16061?style=flat-square&logo=ko-fi&logoColor=white)](https://ko-fi.com/danieleliasdiamonvazquez)

---

*Herramienta Android nativa para leer, escribir, verificar, comparar y borrar memorias EEPROM y Flash*
*mediante programadores TL866II+, TL866A, TL866CS, T48, T56 y T76 por USB OTG sin root.*

</div>

---

## 📋 Descripción

**EEPROM Flasher** es una aplicación Android profesional de código abierto diseñada para la interacción directa con memorias EEPROM, Flash SPI, EPROM paralelas, microcontroladores y dispositivos lógicos desde teléfonos y tabletas Android mediante conexión USB OTG directa, sin requerir permisos de superusuario (root).

El proyecto integra el motor nativo [minipro](https://gitlab.com/DavidGriffith/minipro) compilado para ARM y x86 de 32 y 64 bits y para RISC-V de 64 bits junto con un puente [libusb](https://github.com/libusb/libusb) personalizado que intercepta descriptores de archivo del USB Host API de Android.

---

## 📥 Descarga

- [Notas de GitHub y Google Play de la versión 2.3.8](RELEASE_NOTES_v2.3.8.md) (`versionCode 22`).
- Google Play utiliza un AAB con `armeabi-v7a`, `arm64-v8a`, `x86` y `x86_64`.
- Los [lanzamientos de GitHub](https://github.com/Danielk10/Lector-De-Memorias/releases) incluyen APK y AAB de cinco ABI, con `riscv64` experimental para API 36 o superior.

> La release de producción **no incluye emulación**. La variante `demo` (`./gradlew assembleDemo`) existe solo para pruebas locales del flujo de notificación/servicio en primer plano y no se publica.

---

## ✨ Características Principales

| Característica | Descripción |
|---|---|
| 🔍 **Auto-detectar Chip** | Identifica automáticamente el chip insertado en el programador |
| 📚 **Catálogo de Chips (CATALOGO)** | Selector rápido con búsqueda en tiempo real categorizado por familias de circuitos integrados |
| ➕ **Agregar Chips Propios** | Agrega y guarda modelos de chips personalizados en la lista persistente |
| 📖 **Lectura y Respaldo** | Lee el contenido íntegro de la memoria física y genera respaldos binarios |
| ✏️ **Escritura y Flasheo** | Graba archivos binarios `.bin` o Intel `.hex` directamente en la memoria |
| ✅ **Verificación** | Compara el contenido de la memoria física contra el archivo cargado |
| 🗑️ **Borrado Seguro** | Borra completamente la memoria del integrado con confirmación de seguridad |
| 🔢 **Visor Hexadecimal** | Inspección de volcados con visualización de direcciones, bytes hexadecimales y ASCII |
| ⚖️ **Comparador de Binarios** | Comparador Diff con resaltado de discrepancias, porcentaje de cambio y conteo de bytes |
| 🔌 **Diagramas de Pinouts** | Diagramas esquemáticos renderizados en Canvas para ZIF40, SOIC8, 24Cxx, 93Cxx, DIP32, ICSP, AVR ISP y PLCC32 |
| 💾 **Exportación Segura** | Exportación de volcados leídos del chip mediante el Storage Access Framework |
| 💻 **Terminal Interactiva** | Consola local con comandos de archivos en sandbox, shell de Android, tuberías/redirecciones, historial, portapapeles, cursor, tabulador, abortar, limpiar y comandos nativos/atajos de `minipro`; textos traducidos en inglés/español |
| 🛠️ **Herramientas de la app en la terminal** | `vault` (Bóveda Antibrick, Pro), `integrity` (hashes, Pro), `report` (informe técnico, Pro), `hex`, `diff` y `pro`; las funciones Pro piden compra permanente o pase por video |
| 🔔 **Servicio en Primer Plano** | Notificación persistente de estado durante lecturas, escrituras, verificaciones, borrados y autodetecciones de `minipro` para que Android no interrumpa la operación; solicita `POST_NOTIFICATIONS` en Android 13+ |
| 📁 **Carpeta de trabajo** | Ruta elegida por el usuario persistida y usada como ubicación inicial al cargar y guardar ROMs, con respaldo SAF si no hay gestor de archivos |
| 🔐 **Suite Pro** | Bóveda Antibrick con copias automáticas, verificador de integridad (MD5/SHA-1/SHA-256/CRC32), editor HEX con deshacer/rehacer, diff avanzado por sectores, informe técnico y sin anuncios |
| 📋 **Portapapeles Rápido** | Copia la salida completa de la consola con pulsación prolongada o botón dedicado |
| 🛡️ **Acerca de y Licencias** | Información técnica y reconocimiento de licencias de código abierto |

---

## 🎯 Programadores Compatibles y Base de Datos

| Programador | VID:PID | Dispositivos Soportados | Estado |
|---|---|---|---|
| 🟢 **TL866II+** | `04D8:00E0` / `A466:0A53` | 29,774 dispositivos (+47 custom) | ✅ Soportado |
| 🟢 **TL866A** | `04D8:00DE` / `04D8:E11C` | 14,162 dispositivos (+46 custom) | ✅ Soportado |
| 🟢 **TL866CS** | `04D8:00DF` / `04D8:E11C` | 14,162 dispositivos (+46 custom) | ✅ Soportado |
| 🟢 **XGecu T48** | `A466:0A53` / `2E8A:000A` | 29,739 dispositivos | ✅ Soportado |
| 🟢 **XGecu T56** | `A466:0A53` / `2E8A:0005` | 32,513 dispositivos | ✅ Soportado |
| 🟢 **XGecu T76** | `A466:1A86` | 34,607 dispositivos | ✅ Soportado |
| 🟢 **Logic IC Tester** | Modo de prueba lógica | 283 circuitos integrados (+6 custom) | ✅ Soportado |

> **Detección de modelo:** TL866II+, T48 y T56 comparten el VID:PID `A466:0A53`.
> Tras conceder el permiso USB, la app ejecuta `minipro -k` para leer el tipo
> real de firmware y seleccionar automáticamente TL866II+, T48, T56 o T76.

---

## 📐 Diagramas de Conexión y Pinouts Incluidos

1. **Socket ZIF 40 Pines**: Regla de alineación universal para programadores TL866 y T48.
2. **SPI Flash SOIC8 / SOP8 / DIP8 serie 25xxx**: Pinout estándar, CS#, DO, WP#, GND, DI, CLK, HOLD#, VCC.
3. **I2C EEPROM SOIC8 / DIP8 serie 24Cxx**: A0, A1, A2, GND, SDA, SCL, WP, VCC.
4. **Microwire EEPROM serie 93Cxx**: CS, SK, DI, DO, GND, ORG en 8 y 16 bits, NC, VCC.
5. **Memorias Paralelas Flash y EPROM DIP28 / DIP32**: Buses de direcciones A0 a A18, datos D0 a D7, control /CE, /OE, /WE, VPP.
6. **Puerto ICSP 6 Pines**: VPP/MCLR, VCC, GND, PGD/MOSI, PGC/SCK, AUX/MISO para programación en circuito.
7. **Conectores AVR ISP de 6 y 10 Pines**: MISO, SCK, RESET, VCC, MOSI, GND.
8. **Adaptador PLCC32 a DIP32**: Mapeo, orientación y marcas de alineación para chips BIOS y Flash.

---

## 🏗️ Arquitectura del Sistema

```
┌─────────────────────────────────────────────────────────────┐
│                    Android App (Java)                       │
│  ┌──────────────┐ ┌─────────────┐ ┌─────────────┐ ┌──────┐  │
│  │ MainActivity │ │  HexViewer  │ │   HexDiff   │ │Policy│  │
│  └──────┬───────┘ └─────────────┘ └─────────────┘ └──────┘  │
│         │                                                   │
│  ┌──────▼───────┐    ┌─────────────────┐ ┌───────────────┐  │
│  │ UsbController│───▶│ MiniproExecutor │ │  PinoutView   │  │
│  └──────┬───────┘    └────────┬────────┘ └───────────────┘  │
│         │ FD                  │                             │
│  ┌──────▼───────┐    ┌────────▼────────┐ ┌───────────────┐  │
│  │   JNI Bridge │    │libminipro_bin.so│ │  FileManager  │  │
│  │ (native-lib) │    │  (ELF arm64)    │ │ (MediaStore)  │  │
│  └──────┬───────┘    └────────┬────────┘ └───────────────┘  │
│         │                     │                             │
│  ┌──────▼─────────────────────▼────────┐                    │
│  │      libusb_1_0.so (parcheada)      │                    │
│  │      ANDROID_USB_FD Interception    │                    │
│  └─────────────────────────────────────┘                    │
└─────────────────────────────────────────────────────────────┘
```

Componentes añadidos en la versión 2.3.7:

- **TerminalExecutor:** intérprete local con sandbox, comandos de archivos, shell de Android, historial y delegación de comandos nativos de `minipro` y herramientas de la app.
- **MiniproOperationService:** servicio en primer plano (`dataSync`) con notificación persistente para operaciones nativas largas.
- **WorkspaceFiles:** oculta y protege los directorios internos del runtime en la terminal y selectores.
- **ChipEmulation:** emulación exclusiva de la variante `demo`; las variantes `release` y `debug` compilan un stub sin emulación.
- **Carpeta de trabajo:** URI persistente usada como directorio inicial de los selectores de carga y guardado.

---

## 💻 Terminal Interactiva y Notificaciones

- La terminal trabaja dentro del espacio de trabajo privado de la app (`~` = `filesDir`). Los directorios internos (`usr`, `bin`, `lib`, `share`, preferencias, bases de datos y archivos internos) quedan ocultos y protegidos.
- Comandos de archivo: `pwd`, `ls`, `cd`, `cat`, `touch`, `mkdir`, `cp`, `mv`, `rm`/`del`, `echo`, `clear`, `history`, `help`.
- Comandos nativos: `minipro <argumentos>` (cualquier opción nativa), además de atajos `read`, `write`, `verify`, `erase`, `probe`, `chip` y `programmer`.
- Herramientas de la app desde la terminal: `vault` (Bóveda Antibrick, Pro), `integrity` (hashes, Pro), `report` (informe técnico, Pro), `hex` (visor/editor HEX), `diff` (comparador) y `pro` (acceso Pro). Las funciones Pro piden desbloqueo con compra permanente o pase de video.
- Herramientas del shell de Android (`grep`, `wc`, `sha256sum`, etc.) y operadores `|`, `>`, `>>`, `;`, `&&` funcionan dentro del sandbox.
- Los comandos interactivos/TUI (`vi`, `top`, `less`, `sh` sin `-c`, `logcat` sin `-d`, etc.) se rechazan y la entrada estándar de `minipro` se redirige a `/dev/null`.
- Las operaciones nativas de `minipro` usan un servicio en primer plano (`MiniproOperationService`) con notificación persistente. En Android 13+ se solicita `POST_NOTIFICATIONS`.
- Todos los textos de la terminal están en `values/strings.xml` y `values-es/strings.xml`; las teclas de ayuda y los mensajes de archivos se muestran en el idioma del dispositivo.
- El acceso Pro de la barra superior conserva la estrella blanca; los ítems del menú usan solo texto.

## 🔧 Compilación y Construcción

### Requisitos

- Android SDK 37 (Build Tools 37.0.0)
- NDK 30.0.14904198 rc1
- CMake 4.1.2
- JDK 21

### Compilación desde terminal

```bash
# Ejecutar pruebas unitarias
./gradlew testDebugUnitTest

# Compilar APK Release (producción firmada)
./gradlew assembleRelease

# Compilar Android App Bundle para Google Play
./gradlew -PincludeRiscv=false bundleRelease

# Variante demo local (emulación solo para pruebas, no publicar)
./gradlew assembleDemo
```

Salidas principales en `/tmp/mini`:

- **APK Release:** `/tmp/mini/outputs/apk/release/app-release.apk`
- **AAB Release:** `/tmp/mini/outputs/bundle/release/app-release.aab`
- **APK Demo:** `/tmp/mini/outputs/apk/demo/app-demo.apk`

La firma usa `keystore.properties` con el keystore `firma_eeprom_flasher.jks` del directorio home (alias `minipro`).

### Compilación nativa con NDK r30

El repositorio incluye los dos archivos nativos de cada ABI. Para regenerarlos en Linux y verificar la entrega, consulta la [guía de arquitecturas](GUIA_ARQUITECTURAS_NDK.md).

```bash
bash build_all_engines_android.sh --with-riscv64
python3 tools/ndk/check_elf.py app/src/main/jniLibs
bash tools/build_distributions.sh
```

### Emulador Local y Pruebas en PC

Para probar `minipro` y la interacción con chips (EEPROM y SPI Flash) en un entorno Linux x86_64 sin necesidad de hardware físico ni dispositivo Android, consulta la guía del [Emulador Local TL866II+](EMULADOR_LOCAL.md).

---

## Validación de la versión 2.3.8

- MiniPro 0.7.4 arranca desde `libminipro_bin.so`. El parche de `libusb_1_0.so` permite reutilizar el descriptor USB de Android. La app resuelve zlib desde el sistema.
- Se verifican la arquitectura ELF, la alineación de 16 KiB, las dependencias, la ruta de las bases de datos y el parche USB en cada ABI.
- Para comparar una lectura sin hardware físico se puede utilizar el [emulador local](EMULADOR_LOCAL.md). La variante de distribución excluye la emulación.

---

## 📄 Licencias y Atribuciones

- **EEPROM Flasher**: [GNU GPLv3](LICENSE)
- **minipro**: [GNU GPLv3](https://gitlab.com/DavidGriffith/minipro) — David Griffith y colaboradores
- **libusb**: [GNU LGPLv2.1](https://github.com/libusb/libusb) — libusb contributors
- **usb-serial-for-android**: [MIT](https://github.com/mik3y/usb-serial-for-android) — mik3y
- **AndroidX & Material Design**: [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0)

---

## ☕ Apoyo y Donaciones

Si este proyecto te ha sido de utilidad y deseas apoyar el desarrollo continuo:

[![Buy Me A Coffee](https://img.buymeacoffee.com/button-api/?text=Cómprame%20un%20café&emoji=☕&slug=danielpdiai&button_colour=FFDD00&font_colour=000000&font_family=Cookie&outline_colour=000000&coffee_colour=ffffff)](https://buymeacoffee.com/danielpdiai)
[![Support me on Ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/danieleliasdiamonvazquez)

---

<div align="center">

**Desarrollado por Daniel Diamon** ([@Danielk10](https://github.com/Danielk10))  
*Tinaquillo, Cojedes, Venezuela*

</div>
