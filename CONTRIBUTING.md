# Contribuciones / Contributing

¡Las contribuciones, reportes de bugs e ideas de la comunidad son bienvenidas!

## Cómo reportar un problema
Abre un *Issue* en GitHub incluyendo:
1. Modelo de teléfono y versión de Android.
2. Versión de la APK (visible en la cabecera del launcher, ej. `v1.3.5`).
3. Perfil gráfico y preset de controles usados (2/3/4 dedos, mando o giroscopio).
4. Pasos para reproducir el problema.

## Cómo contribuir código
1. Haz un *Fork* del repositorio y crea una rama descriptiva (`git checkout -b feature/mi-mejora`).
2. Mantén los textos de interfaz bilingües en `app/src/main/res/values/strings.xml` (EN) y `app/src/main/res/values-es/strings.xml` (ES).
3. Asegúrate de que compile sin errores con `gradle assembleRelease`.
4. Abre un *Pull Request* explicando los cambios.

> **Importante:** Nunca subas archivos con derechos de autor de UT2004 (`.u`, `.ut2`, `.utx`, `.uax`, `.usx`, etc.) al repositorio.
