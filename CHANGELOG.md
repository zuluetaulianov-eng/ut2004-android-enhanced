# Changelog

## v1.5.2-enhanced (versionCode 10502)
* **Gestor de Mods mejorado (`ModManager`):**
  * Soporte para archivos `.ini` propios de mods en `System/` (manteniendo protegidos los `.ini` base).
  * Detección automática de `.zip` de **Conversiones Totales (`UT2004Mod.ini`)** para extraerlos aislados en `UT2004/<NombreMod>/`.
  * Detección de **Voice Packs** en `Speech/` (`.uax`).
* **Enlace directo oficial a OldUnreal** en la tarjeta de *Almacenamiento* del launcher para usuarios nuevos que necesiten conseguir su copia autorizada de PC.

## v1.5.1-enhanced (versionCode 10501)
* **Selector de Estilo de Movimiento (3 modos) en `CONTROLES`:**
  * **Joystick Táctil Fijo (clásico móvil):** visible en pantalla, radio cómodo (`48 dp`), centro fijo y **movible desde el Editor HUD**.
  * **Joystick Táctil Flotante (suave):** aparece donde apoyes el pulgar izquierdo con radio suave de `46 dp` sin que el centro derive.
  * **Stick Flotante Rápido (original UT2004):** recorrido ultracorto para *strafe* instantáneo tipo PC.

## v1.5.0-enhanced (versionCode 10500)
* **Nuevo icono y emblema oficial** basado en la silueta auténtica de la **"U" de Unreal** con acabado metálico en acero cepillado y reflejos ámbar/cian (todos los `mipmap`, icono redondo, adaptativo y cabecera del launcher).
* **Control de Escala de Resolución 3D (`100%`, `85%`, `75%`, `60%`, `50%`):** escala el framebuffer OpenGL ES manteniendo la proporción exacta de pantalla y el HUD táctil al 100% de nitidez nativa (con calibración automática del Modo Trackpad y toque directo).
* **Tarjeta *"Extras y Desbloqueos (Offline)"*** reubicada directamente en la pestaña **`JUGAR`** para encontrar al instante el **Desbloqueo de los 3 Bosses (`Malcolm`, `ClanLord`, `Xan`)** y el **Botón de Cheats (`CMD`)**.

## v1.4.2-enhanced (versionCode 10402)
* **Launcher organizado en 3 pestañas (`JUGAR` | `VIDEO Y AUDIO` | `CONTROLES`)**, auto-colapsado de *Almacenamiento* cuando el juego ya está listo y botones de *Restaurar recomendados*.
* **Desbloqueo de los 3 Bosses (`Malcolm`, `ClanLord`, `Xan`)** opcional desde el launcher (desactivado por defecto).
* **Menú emergente de Cheats / Comandos (`CMD`)** opcional para partidas con bots (desactivado por defecto), con cabecera, botón `✕` y confirmación visual breve.
* **HUD táctil más despejado:** utilidades (`TAB`, `3P`, `DRV`, `CMD`) agrupadas en franja superior compacta dejando libre toda la zona central derecha para apuntar.
* **Barra de Menú plegable (`−` / `☰`):** permite ocultarla a un mini botón en la esquina superior para acceder sin estorbos a las pestañas superiores de UT2004.

## v1.4.1-enhanced (versionCode 10401)
* Corrección en `ModManager` para validar `ServerPackages` en `System/`, `Textures/`, `Animations/`, `StaticMeshes/` y `Sounds/` (cero falsos positivos).
* Validación previa de permiso de escritura en almacenamiento externo y botón *Partida rápida con mutators* en `ModsActivity`.

## v1.4.0-enhanced (versionCode 10400)
* **Gestor Seguro de Mods y Addons (`ModsActivity` + `ModManager`):**
  * Instalador de `.zip` con clasificación automática por tipo de archivo (`.ut2`, `.u`, `.ucl`, `.upl`, `.utx`, `.usx`, `.ukx`, `.uax`, `.ogg`, `.ka`) y registro de manifiesto para **desinstalación atómica limpia** sin afectar archivos base.
  * Protección estricta contra sobrescritura de archivos críticos (`UT2004.ini`, `User.ini`, `Core.u`, `Engine.u`, etc.) y bloqueo automático de binarios Windows incompatibles (`.dll`, `.exe`).
  * Detección automática de **Conversiones Totales (`-mod=`)** con lanzamiento en 1 toque y tamaño en MB.
  * Escáner de **Mutators (`.ucl`)** con checkboxes y botón **Modo Seguro (desactivar todos)**.
  * Utilidad **Limpiar caché y verificar integridad**: limpia `Cache/`, repara personajes eliminados en `User.ini` (evita huecos vacíos en la selección de personajes) y detecta `ServerPackages` huérfanos.

## v1.3.5-enhanced (versionCode 10305)
* Añadido apartado **Acerca del Proyecto y Aviso Legal** (bilingüe ES/EN) en el launcher con créditos a **Capython**, mención transparente del uso de agente de IA y enlace al repositorio en GitHub.
* Añadida documentación completa de código abierto (`README.md`, `LICENSE`, `CHANGELOG.md`, `CONTRIBUTING.md`, `.gitignore`).

## v1.3.4-enhanced (versionCode 10304)
* Posicionamiento inteligente del botón `SEAT` para evitar solapamiento si `DRV` está cerca del borde izquierdo.
* Sanitización del nombre de jugador en Multijugador.
* Protección de ciclo de vida en el escáner LAN y mensajes precisos según almacenamiento interno/externo.
* Sincronización instantánea del switch *Disparo asistido* al cambiar preset de HUD.
* Añadido permiso `VIBRATE` para vibración en mandos físicos compatibles.

## v1.3.3-enhanced (versionCode 10303)
* **Pantalla dedicada `MultiplayerActivity`:** nombre de jugador, IP local automática, conexión directa IP:Puerto, favoritos, escáner LAN UDP y Host rápido.
* **Modo Vehículo (`DRV`) + `SEAT`:** stick analógico amplio y fijo (`44 dp`) con curva cuadrática suave para conducción.
* **6 mejoras UX de control:** umbral `4 dp` en Aim-on-Fire, sensibilidad vertical `Y` independiente (`0.70x`), apertura automática de la Rueda Radial de Armas (`170 ms`), bloqueo multi-touch en stick izquierdo, `RIGHT_FIRE_ASSIST` opcional y aceleración suave en Trackpad de menú.
* **Mira superpuesta personalizada** opcional (desactivada por defecto).

## v1.3.2-enhanced (versionCode 10302)
* Corrección de `GraphicsConfig` para aplicar FOV, cámara, brillo/gamma y audio incluso con perfil *"Por defecto del juego"*.
* Soporte de arrastrar sliders manteniendo `CLICK` en Modo Trackpad de menú.
* Transición instantánea menú ↔ combate y cooldown anti-solapamiento en `DODGE`.
* Tercera persona (`3P`) más cercana (`CloseBehindView` / `CameraDist 4.8`) y FOV base configurable.
* Secciones avanzadas explicadas: **Cámara, FOV y Armas** y **Audio Avanzado (OpenAL 3D/HRTF)**.

## v1.3.1-enhanced (versionCode 10301)
* Reconstrucción limpia en proyecto Android Gradle (eliminado todo código inyectado de terceros, SDL 2.32.11 oficial, compatibilidad `arm64-v8a` / `armeabi-v7a` / `x86_64`).
* Icono propio con la "U" metálica (adaptativo + todos los `mipmap`) y rediseño estético del launcher con tarjetas colapsables bilingües (ES/EN).
* Controles táctiles de arena shooter: Aim-on-Fire, botón `DODGE`, Rueda Radial de Armas, aceleración de cámara, presets 2/3/4 dedos, Editor HUD y Modo Menú Inteligente.
