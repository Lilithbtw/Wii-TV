# Paquete del Canal Mii

Sin paquete, el Canal Mii se dibuja por código. Con el paquete usa las caras, los pelos, las narices y las barbas en 3D, los íconos del editor, la interfaz de la plaza, el ícono del menú y los sonidos del canal original.

Opcionalmente, el paquete también trae los cuerpos y la ropa de Tomodachi Life (3DS): cada Mii camina con el cuerpo del juego, en su color favorito, y en el editor (Cuerpo → la remera) se le elige uno de 43 conjuntos. Ver [Ropa de Tomodachi Life](#ropa-de-tomodachi-life).

Este repositorio no trae ningún archivo de Nintendo. Estas herramientas toman los archivos de sus páginas públicas en The Spriters Resource y arman `miipack.zip` en tu computadora. Cada archivo se comprueba con su SHA-256, así que el paquete sale idéntico al que se probó en la TV.

## Requisitos

Python 3 con numpy, pillow y scipy:

```sh
python3 -m pip install --upgrade "pip>=26.2.2"
pip3 install -r tools/miipack/requirements.txt
```

## 1. Bajar los archivos

Los sitios no dejan descargar por script, así que bajá cada uno con el navegador, con el botón de descarga de su página, a una misma carpeta (por ejemplo `~/Downloads`):

| Archivo | Página |
| --- | --- |
| Cuerpos | https://models.spriters-resource.com/wii/miichannel/asset/348210/ |
| Pelos | https://models.spriters-resource.com/wii/miichannel/asset/354343/ |
| Cabezas | https://models.spriters-resource.com/wii/miichannel/asset/354342/ |
| Barbas | https://models.spriters-resource.com/wii/miichannel/asset/354344/ |
| Narices | https://models.spriters-resource.com/wii/miichannel/asset/354345/ |
| Íconos de partes | https://www.spriters-resource.com/wii/miichannel/asset/64626/ |
| Ícono del canal | https://www.spriters-resource.com/wii/miichannel/asset/607367/ |
| Letras | https://www.spriters-resource.com/wii/miichannel/asset/64627/ |
| Plaza Mii | https://www.spriters-resource.com/wii/miichannel/asset/65079/ |
| Banner del menú | https://www.spriters-resource.com/wii/miichannel/asset/64625/ |
| Piso | https://textures.spriters-resource.com/wii/miichannel/asset/378756/ |
| Sonidos | https://sounds.spriters-resource.com/wii/miichannel/asset/423107/ |

Después:

```sh
python3 tools/miipack/fetch.py --from ~/Downloads
```

Reconoce cada archivo por su contenido, no por su nombre. Si falta alguno o cambió en el sitio, te dice cuál.

### Ropa de Tomodachi Life (opcional)

Las páginas de los 44 modelos (el cuerpo con la ropa de siempre y 43 conjuntos) están en `sources.json`, en las entradas `"optional": true`. Bajalos con el navegador igual que los otros, a la misma carpeta, y corré `fetch.py --from` de nuevo. Si faltan, el paquete se arma igual y los cuerpos se dibujan por código.

`bodies.py` pone cada modelo en pose (brazos abajo, seis pasos de caminata, colgando de la mano y saludando) y lo dibuja desde las mismas cuatro vistas que las cabezas, en tres capas que la TV colorea: la ropa, el color favorito y la piel. Para ver un modelo antes de armar todo: `python3 bodies.py --preview "<carpeta del conjunto>" hoja.png`.

## 2. Armar el paquete

```sh
tools/miipack/build.sh
```

Tarda unos 3 minutos (unos minutos más con la ropa de Tomodachi Life) y deja el paquete en `tools/miipack/build/out/miipack.zip`. Para trabajar en otra carpeta, definí `MIIPACK_DIR` antes de los dos pasos.

## 3. Cargarlo en la TV

Con la depuración por red activada, como en el README principal (cambiá la IP por la de tu TV):

```sh
TV_HOST=192.168.1.50 tools/venv/bin/python tools/b64push.py tools/miipack/build/out/miipack.zip /data/local/tmp/miipack.zip
TV_HOST=192.168.1.50 tools/venv/bin/python tools/tv.py 'content write --uri content://com.gathin.tvhome.theme/miipack.zip < /data/local/tmp/miipack.zip; rm /data/local/tmp/miipack.zip; am force-stop com.gathin.tvhome'
```

Apretá Home y el canal ya usa el paquete. Para sacarlo:

```sh
TV_HOST=192.168.1.50 tools/venv/bin/python tools/tv.py 'content delete --uri content://com.gathin.tvhome.theme/miipack.zip; am force-stop com.gathin.tvhome'
```
