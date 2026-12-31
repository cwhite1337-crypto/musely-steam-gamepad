# Performance graphs

The **Performance** page and the gameplay-mode strip show live CPU, GPU, RAM
and temperature graphs. These work with no setup.

## FPS (needs MangoHud)

FPS cannot be read from outside a game, so Musely reads a
[MangoHud](https://github.com/flightlessmango/MangoHud) log. Install MangoHud,
then set the Steam launch option of a game to:

```
MANGOHUD_CONFIG=autostart_log=1,log_interval=250 mangohud %command%
```

The bridge picks up the newest log automatically. Without MangoHud the FPS
graph shows a dash.

## Steam's own FPS monitor

Steam's built-in performance monitor (Settings > In-Game) draws on the PC
screen, but Steam exposes no way to read that number from outside. Musely does
not scrape it. Instead, the **FPS** tile in gameplay mode (and the toggle in
Options) sends Steam's performance-monitor shortcut to the PC so you can switch
the on-screen counter on and off. It sends **Ctrl+F10**; if you changed the
shortcut in Steam, the bridge needs the same key (`perf_overlay` in
`bridge/daemon.py`).

GPU temperature and load currently come from `nvidia-smi` (NVIDIA only); AMD and Intel GPUs show a dash for now.
