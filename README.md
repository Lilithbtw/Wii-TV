# Wii-TV

A quiet, ad-free home screen for Android TV and Google TV, with a Wii-style channel menu (**WiiOS**) as an app you open whenever you like.

![WiiOS on a Philips 65PUD7906](docs/wii-menu.jpg)

Español: [README.es.md](README.es.md)

## Home

Home (`HomeActivity`) is the TV's home screen, in the style of [Ansub/tv-detox](https://github.com/Ansub/tv-detox). It has a big clock and the date, a network icon, and one row of 16:9 app tiles that scrolls sideways. Below that are the TV's HDMI inputs, **Settings** and **Reorganize**, all on a dark painted gradient. Nothing is suggested or advertised.

- **WiiOS is an app.** It's always the first tile on Home, and it also has a tile in the TV's own app row. Opening it plays the welcome screen and shows the channel menu. Back on the bare menu returns to Home.
- **Your tiles.** Until you change anything, up to five installed TV apps follow WiiOS. **Reorganize** adds every other installed app to the row, past a thin divider. Pick an app up with OK, carry it with ◀ ▶ (in front of the divider it's on Home, past it it's off), put it down with OK, and press Back when you're done. Hold OK (or press Menu) on an app for **Remove from Home** and **App info**.
- **Settings tile.** The TV's own settings, the wallpaper (Dusk, Night, Forest, Graphite) and **Choose an interface**.

## WiiOS

A channel menu in the style of the Wii Menu, with twelve channels to a page. You get the segment clock and the date, the round buttons, a pointing hand that follows your selection, and sounds as you move. Each channel is one of your apps, with its own banner.

- **Channels.** 4 × 3 per page; the arrows turn the page. Hold OK (or ☰) on a channel for **Move**, **Hide channel** and **App info**. The order and the hidden list are saved on the device.
- **Bottom buttons.** **WiiOS** opens WiiOS Settings. **SD** opens the first installed media or file app (Kodi, VLC, X-plore, Files…). The **envelope** lists the HDMI inputs and live TV. On a stick, which has no inputs, it lists the channels you opened most recently.
- **WiiOS Settings.** Big Wii-style buttons that open the device's own pages: Display & Picture, Sound, Network & Wi-Fi, Remotes & Bluetooth, Accounts & Sign-in, Captions, Screensaver & Sleep, Language (20+ languages, English by default), HDMI inputs, Date & Time, Accessibility, Apps, Storage, About, and System Update.
- **Mii Channel.** Miis walk around a plaza, with the side buttons (edit, new, delete, help, parade, remote, mail) and a whistle that lines them up by name, favourite, colour or gender. The channel's tile shows the crowd walking. See [Miis and iiMii Maker](#miis-and-iimii-maker).
- **Shop** and **Games.** Wii Shop-style stores. Play apps open their store page. Open-source apps download and install from the channel. **My Games** opens the games already on the device, and web games play full screen. The catalogs are JSON files in this repo (`launcher/app/src/main/res/raw/`).
- **Forecast Channel.** Live weather on its tile and a full forecast screen (Open-Meteo; no API key).
- **Now Playing screensaver.** Album colours, artwork, title and progress of whatever is playing, plus the clock.
- **Sound.** An original menu loop synthesised on the device (`MenuMusic.java`) and Wii-style sounds; both can be switched off. With `MUSIC_DIR`, the install script copies your own tracks to play instead.
- **Remotes and controllers.** TV remotes, plus Xbox, PlayStation and other Bluetooth gamepads (A = OK, B = Back, Y = channel options, LB/RB turn the page, Start opens Settings).

Everything on screen is drawn in code. The APK stays under 800 KB, so it fits TVs with 1 GB of RAM.

### Miis and iiMii Maker

When [iiMii Maker](https://nivium.itch.io/iimii-maker) by Nivium is installed on the TV (package `com.Nivium.iiMiiMaker`), the **Mii Channel** tile opens it. The tile keeps its name, shows iiMii Maker's icon and credits "iiMii Maker by Nivium", and iiMii Maker doesn't get a second channel of its own. iiMii Maker is Nivium's app, not part of this repository: get the Android version from its itch.io page (pay what you want; consider supporting the developer) and install it yourself, for example:

```sh
TV_HOST=192.168.1.50 tools/venv/bin/python -I tools/b64push.py iiMiiMaker.apk /data/local/tmp/iimii.apk
TV_HOST=192.168.1.50 tools/venv/bin/python -I tools/tv.py 'pm install -r /data/local/tmp/iimii.apk; rm -f /data/local/tmp/iimii.apk'
```

iiMii Maker keeps its own characters as `.iimii` files in its own folder. When it isn't installed, the tile opens the built-in Mii Channel instead: a plaza with its own Mii editor. A WiiOS profile that asks for a new Mii always uses the built-in editor, because the profile needs that Mii back.

An optional `miipack.zip`, which you build yourself with [`tools/miipack`](tools/miipack/README.md), swaps in the original channel's faces, hair, interface and sounds. No Nintendo file is in this repository or its releases.

## Other devices

- Step-by-step setup on a streaming stick (Fire TV, onn. 4K, Chromecast with Google TV): [docs/streaming-stick-setup.md](docs/streaming-stick-setup.md)
- 2020–2022 Fire TV Sticks: [docs/fire-tv-stick-2021.md](docs/fire-tv-stick-2021.md)
- Which devices it runs on (and which it can't): [docs/devices.md](docs/devices.md)
- LG TVs (webOS): [docs/lg-tv.md](docs/lg-tv.md)
- Windows and Linux computers: [docs/desktop.md](docs/desktop.md)

On Fire TV, which won't hand Home to another app, the `FireTvHomeService` accessibility service takes the Home button instead. The install script sets this up by itself.

## Install

You need a computer on the same network as the TV, Python 3.10 or later, and debugging turned on on the TV. To build the app yourself you also need JDK 17 and the Android SDK (`platforms;android-34`, `build-tools;34.0.0`). Otherwise, download the `WiiOS-apk` artifact from any CI run and pass it as `APK_FILE`.

Run every command from the repository folder, and replace `192.168.1.50` with your TV's IP address.

1. **Turn on debugging.** Settings → Device Preferences → About: select **Build** seven times. Then, in Developer options, turn on **USB debugging** and **Network debugging** (or **ADB over network**). Note the TV's IP address under Settings → Network & Internet.
2. **Set up the tools.**
   ```sh
   git clone https://github.com/Lilithbtw/Wii-TV.git
   cd Wii-TV
   python3 -m venv tools/venv
   tools/venv/bin/python -m pip install --upgrade "pip>=26.2.2"   # older pip trusts a compromised CA
   tools/venv/bin/pip install -r tools/requirements.txt
   TV_HOST=192.168.1.50 tools/venv/bin/python tools/tv.py --probe
   ```
   The first time, the TV asks whether to allow debugging. Tick "Always allow from this computer" and accept. The key that authorises your computer is kept in `tools/adbkey/`, which git ignores. Don't share it.
3. **Back up.** `TV_HOST=192.168.1.50 tools/backup.sh` saves the app lists, the current home screen, the settings and a screenshot to `backups/<model>/<date>/`. Git ignores that folder, because it holds the TV's serial number and network names.
4. **(Optional) Disable vendor apps.** `TV_HOST=192.168.1.50 tools/disable.sh examples/philips-65pud7906/debloat.txt`. Apps are disabled, not uninstalled. Review the list first and put `#` in front of anything you want to keep. For other brands, [cleanyourtv](https://github.com/Gathin23/cleanyourtv/tree/main/examples) has more than a hundred tested lists.
5. **Install.** `TV_HOST=192.168.1.50 launcher/build-and-install.sh` builds the app, installs it, checks that it starts, disables the stock launcher, and makes **Home** the home screen. If anything goes wrong, it turns the stock launcher back on. With a ready APK: `APK_FILE=app-release.apk TV_HOST=192.168.1.50 launcher/build-and-install.sh`. On Windows: `powershell -ExecutionPolicy Bypass -File launcher\build-and-install.ps1 -TvHost 192.168.1.50`.
6. **Close debugging when you're done.** Turn USB and network debugging off in Developer options, restart the TV, and check with `tools/venv/bin/python tools/adb-closed.py 192.168.1.50`.

Tested on a Philips 65PUD7906 (Android TV 11) and a TCL Google TV (Android 14). It should work on any Android TV 8.0 or later with a 16:9 screen.

## Remote

| Key | On Home | In WiiOS |
| --- | --- | --- |
| Arrows | Move between tiles, inputs and buttons | Move the hand; right from the last column turns the page |
| OK | Open | Open the channel or button |
| Hold OK (or ☰ Menu) | Remove from Home, App info | Move, Hide channel, App info |
| Back | Leaves Reorganize | Closes the open menu; on the bare menu, back to Home |
| Home | — | Back to Home (on Fire TV, hold Home for Settings) |

## Customise

Change what you like and run `launcher/build-and-install.sh` again. Settings live in `launcher/app/src/main/res/values/config.xml` unless noted.

| What | Where |
| --- | --- |
| Which apps come first in WiiOS, in what order | `dock_apps` (package names; the rest follow alphabetically) |
| Apps that never get a channel | `hidden_apps` |
| Sounds / music on or off by default | `wii_sounds`, `wii_music` |
| Live TV app in the inputs list | `live_tv_package` |
| App behind the SD button | `sd_apps` (the first one installed) |
| Where System Update and the Shop catalog look for new builds | `update_repo` (this fork, `Lilithbtw/Wii-TV`: each push to `main` publishes a release) |
| WiiOS notice screen text | `wii_intro_title`, `wii_intro_body`, `wii_intro_continue` in `res/values*/strings.xml` |
| How the sounds sound | `tools/sounds/make_sounds.py` (run it with Python 3 and numpy) |
| WiiOS colours, sizes, positions | Constants at the top of `WiiMenuView.java`; `WiiBase.java`, `WiiPalette.java` |

## Undo

`TV_HOST=192.168.1.50 tools/restore.sh examples/philips-65pud7906/debloat.txt com.google.android.tvlauncher` turns the disabled apps back on and gives Home back to the stock launcher. On Google TV, the last argument is `com.google.android.apps.tv.launcherx`. Then `tools/venv/bin/python tools/tv.py 'pm uninstall com.gathin.tvhome'` removes Home and WiiOS.

## Troubleshooting

- **Home still opens the old launcher.** On Google TV, the setup wizard (`com.google.android.tungsten.setupwraith`) can also claim Home. Read [cleanyourtv's troubleshooting guide](https://github.com/Gathin23/cleanyourtv/blob/main/docs/TROUBLESHOOTING.md) before you disable it: on some TVs it owns the Wi-Fi network.
- **An app is missing.** Check that it isn't in `hidden_apps`, or add it with **Reorganize**.
- **The SD button opens nothing.** None of the apps in `sd_apps` is installed. Add yours to the list.
- **`tv.py` won't connect.** The TV and the computer must be on the same network, debugging must be on, and you must accept the prompt on the TV.

## Disclaimer

This is a fan project. It is not affiliated with or endorsed by Nintendo. "Wii" and "Mii" are trademarks of Nintendo. The repository contains nothing from Nintendo: no logos, fonts, images or sounds. Everything on screen is drawn in code, and the sounds are synthesised by `tools/sounds/make_sounds.py`. iiMii Maker is Nivium's own app. It isn't included here, and this project isn't affiliated with it.

## Credits and licence

- [BuddyCrafted/Wii-TV](https://github.com/BuddyCrafted/Wii-TV): the edition this fork is based on (streaming sticks, Fire TV, Shop, Games, desktop and LG versions).
- [wii-tv](https://github.com/MauroProto/wii-tv) by MauroProto (MIT): the original channel menu and Mii Channel.
- [cleanyourtv](https://github.com/Gathin23/cleanyourtv) by Gathin (MIT): the ADB tools, the disable and restore scripts, and the base of the launcher.
- Home's look follows [Ansub/tv-detox](https://github.com/Ansub/tv-detox).
- The Fire TV Home redirect follows [firetv-glass-launcher](https://github.com/ivantrj/firetv-glass-launcher) by ivantrj (MIT).
- [iiMii Maker](https://nivium.itch.io/iimii-maker) by Nivium: the Mii maker the Mii Channel opens when it's installed (not bundled). All credit for iiMii Maker goes to Nivium.
- Outfit typeface, SIL Open Font License 1.1 (`launcher/FONT-LICENSE-OFL.txt`).
- MIT licence: see [LICENSE](LICENSE).
