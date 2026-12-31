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

GPU temperature and load currently come from `nvidia-smi` (NVIDIA only); AMD and Intel GPUs show a dash for now.
