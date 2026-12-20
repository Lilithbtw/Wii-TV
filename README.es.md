# Wii-TV

Una pantalla de inicio tranquila y sin publicidad para Android TV y Google TV, con un menú de canales al estilo de la Wii (**WiiOS**) como una app que abrís cuando quieras.

![WiiOS en una Philips 65PUD7906](docs/wii-menu.jpg)

English: [README.md](README.md)

## Inicio

Inicio (`HomeActivity`) es la pantalla de inicio de la TV, al estilo de [Ansub/tv-detox](https://github.com/Ansub/tv-detox). Tiene un reloj grande con la fecha, el ícono de la red y una fila de apps en mosaicos 16:9 que se desplaza de costado. Abajo están las entradas HDMI, **Settings** y **Reorganize**, todo sobre un degradado oscuro. No sugiere ni publicita nada.

- **WiiOS es una app.** Siempre es el primer mosaico, y también tiene el suyo en la fila de apps de la TV. Al abrirla aparece la pantalla de aviso y el menú de canales. Atrás en el menú vuelve al inicio.
- **Tus mosaicos.** Mientras no cambies nada, después de WiiOS van hasta cinco apps de TV instaladas. **Reorganize** suma a la fila, después de una línea divisoria, todas las demás apps instaladas. Levantás una app con OK, la llevás con ◀ ▶ (antes de la línea está en el inicio, después no), la dejás con OK y apretás Atrás para terminar. Mantené OK (o apretá Menú) sobre una app para **Remove from Home** y **App info**.
- **Mosaico Settings.** Los ajustes de la TV, el fondo (Dusk, Night, Forest, Graphite) y **Choose an interface**.

## WiiOS

Un menú de canales al estilo del Menú Wii, con doce canales por página. Tiene el reloj de segmentos y la fecha, los botones redondos, una manito que sigue a lo que elegís y sonidos al moverte. Cada canal es una de tus apps, con su propio banner.

- **Canales.** 4 × 3 por página; las flechas cambian de página. Mantené OK (o ☰) sobre un canal para **Move**, **Hide channel** y **App info**. El orden y los canales ocultos se guardan en el dispositivo.
- **Botones de abajo.** **WiiOS** abre los ajustes de WiiOS. **SD** abre la primera app multimedia o de archivos instalada (Kodi, VLC, X-plore, Files…). El **sobre** lista las entradas HDMI y la TV en vivo. En un stick, que no tiene entradas, lista los últimos canales que abriste.
- **Ajustes de WiiOS.** Botones grandes al estilo de la Wii que abren las páginas del propio dispositivo: imagen, sonido, red y Wi-Fi, controles y Bluetooth, cuentas, subtítulos, protector de pantalla, idioma (más de 20; inglés por defecto), entradas HDMI, fecha y hora, accesibilidad, apps, almacenamiento, información y System Update.
- **Canal Mii.** Los Miis pasean por una plaza, con los botones de costado (editar, nuevo, borrar, ayuda, desfile, control, correo) y un silbato que los forma por nombre, favorito, color o género. El mosaico del canal muestra a la gente caminando. Ver [Miis e iiMii Maker](#miis-e-iimii-maker).
- **Shop** y **Games.** Tiendas al estilo del Canal Tienda Wii. Las apps de Play abren su página en la tienda. Las apps de código abierto se descargan e instalan desde el canal. **My Games** abre los juegos que ya están en el dispositivo, y los juegos web se juegan en pantalla completa. Los catálogos son archivos JSON de este repo (`launcher/app/src/main/res/raw/`).
- **Canal del Tiempo.** El clima en vivo en su mosaico y un pronóstico completo (Open-Meteo; sin clave de API).
- **Protector Now Playing.** Los colores, la tapa, el título y el avance de lo que esté sonando, más el reloj.
- **Sonido.** Una música de menú original que se sintetiza en el dispositivo (`MenuMusic.java`) y sonidos al estilo de la Wii; los dos se pueden apagar. Con `MUSIC_DIR`, el script de instalación copia tus propios temas para que suenen en su lugar.
- **Controles y joysticks.** El control de la TV, y joysticks Bluetooth de Xbox, PlayStation y otros (A = OK, B = Atrás, Y = opciones del canal, LB/RB cambian de página, Start abre los ajustes).

Todo lo que se ve está dibujado por código. El APK pesa menos de 800 KB, así entra en TVs con 1 GB de RAM.

### Miis e iiMii Maker

Si [iiMii Maker](https://nivium.itch.io/iimii-maker), de Nivium, está instalado en la TV (paquete `com.Nivium.iiMiiMaker`), el mosaico **Canal Mii** lo abre. El mosaico conserva su nombre, muestra el ícono de iiMii Maker y da el crédito "iiMii Maker de Nivium", e iiMii Maker no aparece como un segundo canal. iiMii Maker es una app de Nivium, no forma parte de este repositorio: bajá la versión para Android desde su página de itch.io (pagás lo que quieras; si podés, apoyá al desarrollador) e instalala vos, por ejemplo así:

```sh
TV_HOST=192.168.1.50 tools/venv/bin/python -I tools/b64push.py iiMiiMaker.apk /data/local/tmp/iimii.apk
TV_HOST=192.168.1.50 tools/venv/bin/python -I tools/tv.py 'pm install -r /data/local/tmp/iimii.apk; rm -f /data/local/tmp/iimii.apk'
```

iiMii Maker guarda sus personajes como archivos `.iimii` en su propia carpeta. Si no está instalado, el mosaico abre el Canal Mii propio: una plaza con su propio editor de Miis. Un perfil de WiiOS que pide un Mii nuevo siempre usa el editor propio, porque el perfil necesita que le devuelvan ese Mii.

Un `miipack.zip` opcional, que armás vos con [`tools/miipack`](tools/miipack/README.md), pone las caras, peinados, interfaz y sonidos del canal original. Ni este repositorio ni sus versiones traen archivos de Nintendo.

## Otros dispositivos

- Paso a paso en un stick (Fire TV, onn. 4K, Chromecast con Google TV): [docs/streaming-stick-setup.md](docs/streaming-stick-setup.md) (en inglés)
- Fire TV Stick de 2020 a 2022: [docs/fire-tv-stick-2021.md](docs/fire-tv-stick-2021.md)
- En qué dispositivos anda (y en cuáles no): [docs/devices.md](docs/devices.md)
- TVs LG (webOS): [docs/lg-tv.md](docs/lg-tv.md)
- Computadoras con Windows y Linux: [docs/desktop.md](docs/desktop.md)

Fire TV no le cede Home a otra app, así que el servicio de accesibilidad `FireTvHomeService` toma el botón Home. El script de instalación lo configura solo.

## Instalación

Necesitás una computadora en la misma red que la TV, Python 3.10 o posterior y la depuración activada en la TV. Para compilar la app vos también necesitás JDK 17 y el Android SDK (`platforms;android-34`, `build-tools;34.0.0`). Si no, bajá el artefacto `WiiOS-apk` de cualquier ejecución de CI y pasalo como `APK_FILE`.

Corré todos los comandos desde la carpeta del repositorio. Cambiá `192.168.1.50` por la IP de tu TV.

1. **Activá la depuración.** Ajustes → Preferencias del dispositivo → Información: tocá **Compilación** siete veces. Después, en Opciones para desarrolladores, activá **Depuración por USB** y **Depuración por red** (o **ADB por red**). Anotá la IP de la TV en Ajustes → Red e Internet.
2. **Prepará las herramientas.**
   ```sh
   git clone https://github.com/Lilithbtw/Wii-TV.git
   cd Wii-TV
   python3 -m venv tools/venv
   tools/venv/bin/python -m pip install --upgrade "pip>=26.2.2"   # un pip más viejo confía en una CA comprometida
   tools/venv/bin/pip install -r tools/requirements.txt
   TV_HOST=192.168.1.50 tools/venv/bin/python tools/tv.py --probe
   ```
   La primera vez la TV pregunta si permitís la depuración. Marcá "Permitir siempre desde esta computadora" y aceptá. La clave que autoriza a tu computadora queda en `tools/adbkey/`, que git ignora. No la compartas.
3. **Hacé un respaldo.** `TV_HOST=192.168.1.50 tools/backup.sh` guarda la lista de apps, la pantalla de inicio actual, los ajustes y una captura en `backups/<modelo>/<fecha>/`. Git ignora esa carpeta, porque tiene el número de serie y los nombres de red de la TV.
4. **(Opcional) Desactivá apps del fabricante.** `TV_HOST=192.168.1.50 tools/disable.sh examples/philips-65pud7906/debloat.txt`. Las apps se desactivan, no se desinstalan. Revisá la lista antes y poné `#` adelante de lo que quieras conservar. Para otras marcas, [cleanyourtv](https://github.com/Gathin23/cleanyourtv/tree/main/examples) tiene más de cien listas probadas.
5. **Instalá.** `TV_HOST=192.168.1.50 launcher/build-and-install.sh` compila la app, la instala, comprueba que abre, desactiva el launcher original y deja **Inicio** como pantalla de inicio. Si algo sale mal, vuelve a activar el launcher original. Con un APK ya hecho: `APK_FILE=app-release.apk TV_HOST=192.168.1.50 launcher/build-and-install.sh`. En Windows: `powershell -ExecutionPolicy Bypass -File launcher\build-and-install.ps1 -TvHost 192.168.1.50`.
6. **Cerrá la depuración al terminar.** Desactivá la depuración por USB y por red en Opciones para desarrolladores, reiniciá la TV y comprobalo con `tools/venv/bin/python tools/adb-closed.py 192.168.1.50`.

Probado en una Philips 65PUD7906 (Android TV 11) y una TCL con Google TV (Android 14). Debería andar en cualquier Android TV 8.0 o posterior con pantalla 16:9.

## Usarlo con el control

| Tecla | En Inicio | En WiiOS |
| --- | --- | --- |
| Flechas | Se mueven entre mosaicos, entradas y botones | Mueven la manito; desde la última columna pasan de página |
| OK | Abre | Abre el canal o el botón |
| Mantener OK (o ☰ Menú) | Remove from Home, App info | Move, Hide channel, App info |
| Atrás | Sale de Reorganize | Cierra el menú abierto; en el menú, vuelve al inicio |
| Home | — | Vuelve al inicio (en Fire TV, mantenelo para los ajustes) |

## Personalizar

Cambiá lo que quieras y volvé a correr `launcher/build-and-install.sh`. Salvo que se diga otra cosa, todo está en `launcher/app/src/main/res/values/config.xml`.

| Qué | Dónde |
| --- | --- |
| Qué apps van primero en WiiOS, y en qué orden | `dock_apps` (nombres de paquete; las demás siguen en orden alfabético) |
| Apps que nunca son canal | `hidden_apps` |
| Sonidos y música prendidos o apagados por defecto | `wii_sounds`, `wii_music` |
| App de TV en vivo de la lista de entradas | `live_tv_package` |
| App del botón SD | `sd_apps` (la primera instalada) |
| Dónde buscan novedades System Update y el catálogo del Shop | `update_repo` (este fork, `Lilithbtw/Wii-TV`: cada push a `main` publica una versión) |
| Textos de la pantalla de aviso de WiiOS | `wii_intro_title`, `wii_intro_body`, `wii_intro_continue` en `res/values*/strings.xml` (`values-es-rAR` usa voseo) |
| Cómo suenan los sonidos | `tools/sounds/make_sounds.py` (corrélo con Python 3 y numpy) |
| Colores, tamaños y posiciones de WiiOS | Constantes al principio de `WiiMenuView.java`; `WiiBase.java`, `WiiPalette.java` |

Para ver los nombres de paquete de tus apps: `TV_HOST=192.168.1.50 tools/venv/bin/python tools/tv.py 'pm list packages -3'`.

## Deshacer todo

`TV_HOST=192.168.1.50 tools/restore.sh examples/philips-65pud7906/debloat.txt com.google.android.tvlauncher` reactiva las apps que desactivaste y le devuelve Home al launcher original. En Google TV el último argumento es `com.google.android.apps.tv.launcherx`. Después, `tools/venv/bin/python tools/tv.py 'pm uninstall com.gathin.tvhome'` desinstala Inicio y WiiOS.

## Problemas comunes

- **Home sigue abriendo el launcher viejo.** En Google TV, el asistente de configuración (`com.google.android.tungsten.setupwraith`) también puede reclamar Home. Mirá la [guía de problemas de cleanyourtv](https://github.com/Gathin23/cleanyourtv/blob/main/docs/TROUBLESHOOTING.md) antes de desactivarlo: en algunas TVs es el dueño del Wi-Fi.
- **Falta una app.** Fijate que no esté en `hidden_apps`, o sumala desde **Reorganize**.
- **El botón SD no abre nada.** Tu TV no tiene ninguna de las apps de `sd_apps`. Agregá la tuya a esa lista.
- **`tv.py` no conecta.** La TV y la computadora tienen que estar en la misma red, con la depuración activada, y tenés que aceptar el aviso en la pantalla de la TV.

## Aviso

Es un proyecto de fans. No está afiliado a Nintendo ni tiene su aprobación. "Wii" y "Mii" son marcas de Nintendo. El repositorio no trae nada de Nintendo: ni logos, ni tipografías, ni imágenes, ni sonidos. Todo lo que se ve está dibujado por código, y los sonidos se sintetizan con `tools/sounds/make_sounds.py`. iiMii Maker es una app de Nivium. No viene incluida acá, y este proyecto no está afiliado a ella.

## Créditos y licencia

- [BuddyCrafted/Wii-TV](https://github.com/BuddyCrafted/Wii-TV): la edición en la que se basa este fork (sticks, Fire TV, Shop, Games y las versiones para computadora y LG).
- [wii-tv](https://github.com/MauroProto/wii-tv) de MauroProto (MIT): el menú de canales y el Canal Mii originales.
- [cleanyourtv](https://github.com/Gathin23/cleanyourtv) de Gathin (MIT): las herramientas ADB, los scripts para desactivar y restaurar apps y la base del launcher.
- El aspecto de Inicio sigue a [Ansub/tv-detox](https://github.com/Ansub/tv-detox).
- La redirección de Home en Fire TV sigue a [firetv-glass-launcher](https://github.com/ivantrj/firetv-glass-launcher) de ivantrj (MIT).
- [iiMii Maker](https://nivium.itch.io/iimii-maker) de Nivium: el editor de Miis que abre el Canal Mii cuando está instalado (no viene incluido). Todo el crédito de iiMii Maker es de Nivium.
- Tipografía Outfit, con licencia SIL Open Font License 1.1 (`launcher/FONT-LICENSE-OFL.txt`).
- Licencia MIT: ver [LICENSE](LICENSE).
