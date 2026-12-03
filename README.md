# UT2004 Android — Enhanced Edition

> **Versión comunitaria mejorada y de código abierto del launcher, HUD táctil y experiencia de usuario para Unreal Tournament 2004 en Android.**  
> *Open-source community enhancement of the Android launcher, touch HUD, and gameplay UX for Unreal Tournament 2004.*

---

## Acerca del Proyecto / About

Este proyecto nace como una **reconstrucción limpia en Gradle** y mejora integral basada en un port previo de *Unreal Tournament 2004* para Android (eliminando por completo código promocional inyectado por terceros en reempaquetados y añadiendo herramientas modernas de control, rendimiento, multijugador y estética).

* **Autor:** **Capython**
* **Desarrollo:** Diseñado, auditado y desarrollado con la asistencia de un **agente de IA**.
* **Compatibilidad:** Android 7.0+ (`minSdk 24`, `targetSdk 34`), arquitecturas `arm64-v8a`, `armeabi-v7a` y `x86_64`.
* **Idiomas:** Bilingüe automático (**Español** e **Inglés** según el idioma del dispositivo).

---

## Características Principales / Key Features

### Controles Táctiles de Arena Shooter
* **Editor Visual de HUD (`HudEditorActivity`):** arrastra botones libremente, ajusta tamaño, opacidad, botones extra y disparo izquierdo.
* **3 Presets ergonómicos:** **2 Pulgares**, **3 Dedos** y **4 Dedos (Garra)**, con soporte *safe-area* (`DisplayCutout`) para pantallas con notch, cámara perforada y formatos 20:9 / 21:9.
* **Aim-on-Fire inteligente:** arrastrar el dedo sobre `FIRE` o `ALTFIRE` mueve la cámara (con umbral de `4 dp` para evitar micro-desvíos en disparos de precisión).
* **Botón `DODGE` direccional:** lee la dirección del stick izquierdo y envía el doble toque rápido (`W/A/S/D`) para *dodges* instantáneos.
* **Rueda Radial de Armas (8 sectores):** toque rápido en `WPN` cambia a la siguiente arma; mantener/deslizar abre acceso directo a Shock, Flak, Rocket, Sniper, Link, Minigun, Bio y Translocator.
* **Modo Vehículo (`DRV`) + `SEAT`:** stick analógico amplio y fijo (`44 dp`) con curva cuadrática suave para Scorpion, Manta, Hellbender, Goliath y Raptor, más cambio rápido de asiento (`1 ↔ 2`).
* **Sensibilidad X/Y independiente**, **aceleración de giro rápido 180°**, **Toggle Crouch**, **botón `3P`** (1.ª ↔ 3.ª persona cercana) y **Giroscopio en 3 modos** (Desactivado / Siempre / Solo al disparar).
* **Mira superpuesta opcional** (desactivada por defecto: 4 estilos, 5 colores con contorno oscuro y tamaño ajustable).

### Modo Menú Inteligente (GUI2K4 en Móvil)
* Barra flotante automática al entrar en los menús (`MOUSE/TOUCH`, `CLICK`, `▲`, `▼`, `KB`, `ESC`) que desaparece al iniciar partida.
* **Trackpad virtual** con puntero visual, aceleración suave, clic izquierdo/derecho, arrastrar sliders manteniendo `CLICK` y **scroll con 2 dedos**.
* Botón Atrás de Android mapeado a `ESC` dentro de los menús.

### Gráficos, Cámara y Audio Avanzados
* **Perfiles gráficos** (Por defecto / Bajo / Medio / Alto / Ultra) + **Escala de resolución 3D (`100%` / `85%` / `75%` / `60%` / `50%`)** manteniendo el HUD táctil al 100% de nitidez, caché de memoria (`32–512 MB`), FPS objetivo, Brillo, Gamma, VBO y VSync.
* **Ajuste de FOV móvil:** `AutoFOV`, FOV base (`75°–110°`), `ReferenceAspect` (16:9 / 16:10 / 4:3) y **`WeaponScale`** (`0.20` por defecto para evitar armas estiradas en pantallas panorámicas).
* **Opciones de arma:** Posición (Derecha / Izquierda / Centro / Oculta), armas compactas y balanceo al correr.
* **Audio OpenAL avanzado:** Audio 3D espacial, **HRTF para auriculares**, canales (`16–64`) y modo ahorro de CPU.

### Pantalla Dedicada de Multijugador / LAN
* Nombre de jugador + detección automática de IP Wi-Fi / Hotspot local.
* Conexión directa por `IP:Puerto` + **Servidores Favoritos** (1 toque).
* **Escáner LAN UDP** en Wi-Fi local.
* **Crear partida rápida (Host LAN)** eligiendo modo, mapa y bots.

### Gestor Seguro de Mods y Addons (`ModsActivity`)
* Instalación desde `.zip` con clasificación automática de mapas, personajes, texturas, modelos y mutators.
* **Protección de integridad:** nunca sobrescribe archivos base críticos, bloquea `.dll`/`.exe` de Windows y guarda manifiesto por addon para desinstalación atómica limpia.
* Detección de conversiones totales (`-mod=`), selector rápido de mutators (`.ucl`) con **Modo Seguro**, limpieza de `Cache/` y reparación automática de personajes faltantes en `User.ini`.

---

## Instalación y Uso / Installation

1. Instala la APK más reciente desde la sección **Releases**.
2. Necesitas los archivos de **Unreal Tournament 2004 de PC** (esta app no incluye archivos del juego).
   * **¿No tienes tu copia a mano?** Epic Games autorizó oficialmente a la comunidad de preservación **OldUnreal** a mantener y distribuir gratuitamente los instaladores completos y parches de UT2004:
     * Instaladores oficiales en OldUnreal: https://www.oldunreal.com/downloads/ut2004/full-game-installers/
     * Parches y repositorio de OldUnreal: https://github.com/OldUnreal/UT2004Patches
3. Extrae/instala UT2004 en PC y copia la carpeta `UT2004` (que contenga `System/Core.u`, `Maps/`, `Textures/`, `Sounds/`, etc.) a tu teléfono.
4. Abre el launcher, selecciona la carpeta `UT2004` y opcionalmente cópiala a **memoria interna** para cargas mucho más rápidas.
5. *(Al actualizar entre versiones de este proyecto, puedes instalar la nueva APK directamente encima sin desinstalar ni perder datos).*

---

## Compilar desde Código Fuente / Building from Source

### Requisitos
* **JDK 17**
* **Android SDK** (`compileSdk 36`, `build-tools 35.0.0`)
* **Gradle 8.14+**

### Pasos
1. Clona el repositorio:
   ```bash
   git clone https://github.com/zuluetaulianov-eng/ut2004-android-enhanced.git
   cd ut2004-android-enhanced
   ```
2. Crea un archivo `local.properties` en la raíz apuntando a tu Android SDK:
   ```properties
   sdk.dir=/ruta/a/tu/Android/Sdk
   ```
3. Compila la APK:
   ```bash
   gradle assembleRelease
   ```
   La APK generada quedará en `app/build/outputs/apk/release/app-release.apk`.

---

## Aviso Legal / Legal Notice

* **Unreal Tournament 2004** es marca registrada y propiedad intelectual de **Epic Games, Inc.** y **Digital Extremes**.
* Este proyecto es una mejora comunitaria sin fines de lucro y **NO incluye ni distribuye archivos, mapas, texturas ni ejecutables originales con derechos de autor** del juego.
* El código Java/XML de la capa Android (`com.ut2004.android`) se distribuye bajo licencia **MIT** (ver [LICENSE](LICENSE)). Los bindings de **SDL2** (`org.libsdl.app`) y **OpenAL** pertenecen a sus respectivos autores de código abierto.
