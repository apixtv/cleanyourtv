# APiX theme package

Each theme is uploaded to the future APiX control panel as **one** `.apix-theme.zip` archive. The panel should validate and extract the archive server-side, then use the manifest ID as the theme key (the archive filename is the fallback identifier).

The archive contains:

- `manifest.json`: package format/version, theme ID, display name, theme version, minimum launcher version, description, and optional preview filename.
- `config.json`: the existing CleanYourTV theme configuration.
- `preview.jpg`: optional card preview; the packaging script uses `screenshot.jpg` when `preview.jpg` is absent.
- `wallpaper.jpg` and/or `wallpapers/`: optional original theme artwork.
- `CREDITS.md`: optional credits.

The admin catalogue, not the ZIP, owns `sort_order`, publication state, and package checksum. This lets the dashboard unpack one file and arrange cards independently.

Create one package from each existing theme directory:

```sh
tools/package-theme.sh themes/ambient-glass
tools/package-theme.sh themes/istanbul
tools/package-theme.sh themes/twilight
```

The archives are written to `dist/themes/`. The TV design keeps the permanent built-in Default theme plus at most one downloaded custom theme; a replacement must be downloaded and validated before the previous custom theme is removed.
