# Music Assistant for Kiosk Satellite

Play and control your Music Assistant library from a wall-mounted Kiosk.

Browse your music, podcasts and radio, see what is playing, manage the queue and
control players and groups — all from the touch screen.

By **Mark Andrew** · Version **1.0.0** · [MIT licence](LICENSE)

## What you can do

- Browse albums, artists, tracks, playlists, radio, podcasts and audiobooks.
- Search, mark favourites and choose which Library sections are shown.
- See what is playing, with artwork and live radio information.
- View the queue, reorder it and act on items with a press and hold.
- Choose a player, manage supported groups and set member volumes.
- Show track lyrics and adjust the sound for a supported player.
- Optionally play music on this kiosk itself, in sync with the rest of the house.

It also works as a controller only: leave playback off and use it to run music
playing on other players.

## What you need

- **Kiosk Satellite** with plugin support, on **Android 8.0 or newer**.
- **Home Assistant**, already signed in on the kiosk. The plugin uses that same
  account; there is nothing extra to sign in to.
- **Music Assistant**, either installed as a Home Assistant app and available to
  that account, or running as a **standalone server** (Docker, a VM or another
  host) — see [Standalone Music Assistant server](#standalone-music-assistant-server).
- **Music Assistant 2.10.x** — this release is tested against 2.10.2.

The plugin never changes any Kiosk settings. Two settings on the kiosk do need to
be checked, because Kiosk's own player takes over the screen when music starts and
stops.

## Install

1. Open the [latest release](https://github.com/mark-andrew/kiosk-satellite-music-assistant/releases/latest).
2. Download the plugin file, **`musicassistantplugin-1.0.0.zip`** — not the
   "Source code" archive.
3. On the kiosk, open the **Plugin Manager**, install that ZIP and enable
   **Music Assistant**. Accept only the permissions you are happy with.
4. Open the plugin from its icon.

**Already using an earlier build?** Update in place. Do not uninstall the plugin,
clear its storage or reset pairing — your settings and player identity are kept.

## Set it up

Open the plugin, then **Library → Settings → Plugin**:

1. Choose your **Music Assistant server**. If only one is available it is
   selected for you. For a server that is not a Home Assistant app, fill in
   **Standalone server URL** and **Standalone server token** first (below).
2. Turn on **Enable this kiosk's receiver** if you want music to play from this
   kiosk. Leave **Server override** blank unless you have been told otherwise. A
   blank receiver name follows the kiosk's name; you can type your own.
3. Choose your **Default player** — this kiosk, or another player in your home.
4. Tap **Save**. Each kiosk keeps its own settings.

### Check these on the kiosk

Kiosk's own music player watches for playback starting and stopping, so it needs
turning off where it would run beside this plugin. In **Settings → Media Player**:

- **Sendspin Player** — turn **Enable Sendspin player** off. Otherwise the kiosk
  registers a second player in Music Assistant next to this plugin's receiver.
- **Player source / Player**, **Floating Player**, **Now Playing** — do not point
  Kiosk at the same Music Assistant player this plugin controls, and leave Kiosk's
  floating player card and full screen Now Playing view off. Kiosk shows them
  whenever its player is playing or has a queue, so they would appear alongside
  the plugin's own interface.

The legacy **Previous default format → Follow Kiosk Satellite** setup is the
exception: it drives Kiosk's own Sendspin player and needs it enabled.

### Standalone Music Assistant server

If Music Assistant runs outside Home Assistant, the plugin can connect to it
directly instead of through Home Assistant Ingress:

1. In Music Assistant, open **Settings → Profile** and create a **long-lived
   token** for the account the kiosk should use. Tokens expire after one year.
2. In **Plugin preferences → Connection**, set **Standalone server URL** to the
   server's address, for example `http://192.168.1.20:8095`.
3. Paste the token into **Standalone server token**. Kiosk shows it masked, and
   Remote Admin is the easiest place to paste it.
4. Leave **Music Assistant server** blank, or choose **Standalone Music
   Assistant** if Home Assistant apps are listed too.

Plain `http://` is accepted only for addresses on a private network (192.168.x.x,
10.x.x.x, 172.16–31.x.x, Tailscale 100.64–127.x.x, IPv6 fd00::/8, `.local`,
`.lan`, `.home.arpa`, `.internal`, `.ts.net` and single-word host names).
Anything else needs `https://`. The kiosk must still be signed in to Home
Assistant for kiosk identification. What the plugin may do follows the Music
Assistant account that owns the token, as described below. The receiver finds a
standalone server on the local network automatically, or through **Server
override**.

Standalone mode needs a Kiosk Satellite version that supports `secret` plugin
settings.

### Playback preferences

| Setting | What it does |
| --- | --- |
| Auto-revert after idle | Goes back to your default player after you have finished with a temporary one. Default **60 seconds**; set **0** to switch this off. |
| Ducking | How far the music drops during a voice announcement, as **1–10%** of the current volume. Default **10%**. |
| Prevent screensaver while playing | Keeps the screen awake while music plays. Off by default, and it does not change your Kiosk display settings. |
| Hardware buttons control group volume | Lets the kiosk's volume buttons adjust the whole group this kiosk is playing in. Off by default. |

## What your account can do

Browsing, playback, volume, groups, the queue and playing music on this kiosk
work with any Music Assistant account. Favourites, adding to the library and
creating playlists need the **user** role. Changing sound settings and removing
items from your library need the **admin** role. The plugin never grants or
changes permissions itself.

## Using it

- **Tap** an album or other item to open it, and tap a track, radio station or
  queue item to play it.
- **Press and hold** an item, or tap **⋮**, for the actions available on it.
- **Play** on an album starts it straight away, replacing what is playing.
- Choosing a player for a moment does not change your saved default. Going back
  to the Library returns to the player you selected, and the idle timer can
  return you to the default.
- The queue keeps up if someone skips a track on another kiosk or in the Music
  Assistant app.
- **Close** just puts the interface away — the music carries on.

## Your privacy

- With a Home Assistant app, sign-in is handled by Kiosk and you never type a
  password or token into the plugin. Those Music Assistant sign-in details stay
  in memory and are not written to disk.
- With a standalone server, the token you enter is stored by Kiosk as a masked
  secret setting. It is sent only to that server, as a bearer header, and never
  shown, logged or included in diagnostics.
  Pairing credentials are stored encrypted and tied to that one server.
- Artwork is fetched without your sign-in details and without following redirects.
- Nothing is sent to the plugin's author. Music Assistant, your configured
  providers and the artwork hosts still receive the requests their features need.
- Actions are never retried automatically. If something looks uncertain, check
  the player, queue or library before trying again.

See [SECURITY.md](SECURITY.md) for how to report a security concern.

## Things to know

- **Lyrics are not available for radio playback.** Live station information can
  still appear while playing.
- Artwork, grouping, library actions and sound settings depend on the player you
  are using and the permissions of your account.
- Very long lists are trimmed: narrow your search or filters if a section stops
  growing. Search shows up to 25 results per type.
- Sound settings are staged until you tap **Apply**, so you can try changes and
  cancel them. Your other sound settings are left alone.

## If something isn't working

Open **Plugin preferences → Diagnostics → Check connection** to see the status of
your server, sign-in, players and this kiosk's receiver.

- **No servers listed** — check the Music Assistant app is running in Home
  Assistant and that the kiosk is signed in. For a standalone server, check the
  URL and token; an HTTP 401 means the token was refused or has expired.
- **No sound on this kiosk** — check **Enable this kiosk's receiver**, and
  confirm the kiosk can see the Music Assistant server on your network.
- **Lyrics are missing** — the message **"Lyrics are not available for radio
  playback."** is expected for live radio. Track lyrics depend on your providers.
- **A sound setting is greyed out** — the account signed in on the kiosk does not
  have permission to change it.

## Credits

Independent community plugin by Mark Andrew. Music Assistant, Kiosk Satellite and
the included player components are the work of their respective authors; see
[NOTICE.md](NOTICE.md) and [DEPENDENCIES.md](DEPENDENCIES.md).

Building or testing the plugin yourself? See [docs/DEVELOPING.md](docs/DEVELOPING.md).
