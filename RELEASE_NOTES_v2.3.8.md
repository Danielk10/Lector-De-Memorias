# EEPROM Flasher 2.3.8 · versionCode 22

## GitHub Releases

### Español

- El motor MiniPro 0.7.4 ahora incluye compilaciones para x86 y x86_64 junto con ARMv7 y ARM64. El APK y el AAB de GitHub también incluyen RISC-V de 64 bits experimental desde Android API 36.
- El parche de libusb conserva el descriptor USB autorizado por Android para comunicarse con el programador. Los catálogos de memorias y dispositivos lógicos siguen disponibles sin conexión.
- Los ejecutables, libusb y el puente JNI usan segmentos de carga alineados a 16 KiB. Android proporciona zlib.
- Las pruebas locales cubrieron el catálogo, la terminal, las funciones Pro y las lecturas simuladas de una EEPROM AT24C02C y una Flash SPI W25Q80BV. Las lecturas coincidieron byte a byte con los datos de prueba.

La distribución de producción excluye el emulador de la variante de demostración.

### English

- MiniPro 0.7.4 now runs on x86 and x86_64 as well as ARMv7 and ARM64. The GitHub APK and AAB also include experimental 64-bit RISC-V support starting at Android API 36.
- The libusb patch passes the USB file descriptor authorized by Android to the programmer. The memory and logic chip databases remain available offline.
- MiniPro, libusb and the JNI bridge use 16 KiB load segment alignment. Android supplies zlib.
- Local tests covered the chip database, terminal, Pro features and simulated reads of an AT24C02C EEPROM and W25Q80BV SPI flash. Both reads matched the input byte for byte.

The production build excludes the demo emulator.

## Google Play

### Español
- Añadimos compatibilidad con x86 y x86_64 junto a ARM de 32 y 64 bits.
- Actualizamos el motor nativo para dispositivos con páginas de memoria de 16 KiB.
- Conservamos el acceso al programador por USB OTG y el catálogo de chips sin conexión.

### English
- Added x86 and x86_64 support alongside 32-bit and 64-bit ARM.
- Updated the native engine for devices with 16 KiB memory pages.
- Retained USB OTG programmer access and the offline chip database.
