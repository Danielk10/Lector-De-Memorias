# Ficha Técnica para Google Play Store - EEPROM Flasher

## Información General

* **Nombre de la aplicación:** EEPROM Flasher
* **Versión:** 2.3.8 (`versionCode 22`)
* **Categoría:** Herramientas / Productividad
* **Clasificación de contenido:** Para todos (PEGI 3 / Everyone)
* **Idiomas:** Español, Inglés (Soporte multilingüe general)

---

## Descripción Corta

Programador USB OTG para memorias EEPROM, Flash SPI y microcontroladores.

---

## Descripción Larga

EEPROM Flasher es una herramienta de código abierto (open source) diseñada para la lectura, escritura, verificación y borrado de memorias EEPROM, Flash SPI y microcontroladores directamente desde dispositivos Android compatibles mediante conexión USB OTG.

Esta aplicación permite a profesionales y aficionados de la electrónica interactuar con integrados de memoria sin necesidad de permisos de superusuario (root) en el dispositivo, operando de manera completamente portátil.

### Funciones Principales

* **Detección Automática:** Identificación del chip conectado, en aquellos programadores compatibles que lo soportan.
* **Lectura y Escritura:** Extracción de datos en formato binario (.bin) y grabación a partir de archivos .bin o .hex.
* **Verificación:** Comprobación de que los datos de la memoria coinciden exactamente con el archivo.
* **Terminal Interactiva:** Consola local con comandos de archivos en sandbox, shell de Android, tuberías/redirecciones, historial, portapapeles y atajos nativos de `minipro` (`read`, `write`, `verify`, `erase`, `probe`, `chip`, `programmer`).
* **Servicio en Primer Plano:** Notificación persistente de estado durante operaciones largas de `minipro` para que Android no interrumpa la tarea.
* **Carpeta de Trabajo:** Ruta persistente usada como ubicación inicial para cargar y guardar ROMs.
* **Herramientas Pro:** Bóveda Antibrick, verificador de integridad (MD5/SHA-1/SHA-256/CRC32), editor HEX, comparador avanzado e informe técnico, con compra única o pase temporal de 15 minutos por video recompensado, además de experiencia sin anuncios.
* **Comparador de Binarios:** Herramienta de análisis visual con detección de diferencias y porcentaje de variación entre volcados.
* **Visor Hexadecimal:** Inspección detallada de archivos con direcciones, bytes hexadecimales y ASCII; edición escribible con deshacer/rehacer en Pro.
* **Consulta de Dispositivos:** Base de datos de componentes soportados accesible rápidamente a través del botón CATALOGO.
* **Consola de Operaciones:** Registro en tiempo real para supervisar el progreso de cada transferencia, con historial y copia al portapapeles.

### Familias de Integrados Compatibles (Resumen)

* Memorias Flash SPI (Serie 25)
* Memorias EEPROM I2C (Serie 24)
* Memorias EEPROM Microwire (Serie 93)
* Memorias EEPROM SPI (Serie 95)
* Memorias Paralelas (Series 27, 28, 29, 39)
* Selecciones de Microchip PIC, Atmel AVR y 8051

*(Consulte la lista completa dentro de la aplicación en la sección CATALOGO para confirmar el soporte exacto de su integrado).*

### Hardware Programador Compatible

La aplicación requiere la conexión a través de USB OTG de uno de los siguientes programadores de hardware soportados (basado en la compatibilidad de minipro):

* TL866II+
* TL866A / TL866CS
* XGecu T48
* XGecu T56
* XGecu T76

*Nota: Los programadores genéricos basados en chips CH341A o CH347 no son compatibles actualmente.*

### Requisitos del Sistema

* Dispositivo Android versión 7.0 (Nougat / API 24) o superior (target API 37).
* Soporte nativo para USB Host (OTG) en el teléfono o tableta.
* Adaptador o cable USB OTG para conectar el programador.
* Hardware programador compatible de la lista anterior.

### Privacidad y Seguridad

EEPROM Flasher procesa los archivos de volcado, los comandos de terminal y los datos de memoria de forma estrictamente local en el dispositivo; no envía archivos ni datos del programador USB a servidores del desarrollador. La app es gratuita y se financia con anuncios de Google AdMob (con consentimiento UMP) y una compra única opcional de Pro mediante Google Play Billing; el pase Pro temporal de 15 minutos se obtiene con un video recompensado. No requiere root.

Permisos y características principales: USB Host (OTG), almacenamiento mediante SAF (y lectura externa hasta Android 12), `WAKE_LOCK`, `INTERNET`/estado de red para anuncios y compras, `AD_ID`, `BILLING`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` y `POST_NOTIFICATIONS` (Android 13+) para la notificación del servicio en primer plano. Política de privacidad: https://todoandroid.42web.io/politicasdeprivacidad.html

**Versión publicada** [v2.3.8](RELEASE_NOTES_v2.3.8.md) (versionCode 22). La distribución de Google Play incluye las cuatro ABI de ARM y x86.
