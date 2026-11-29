# Launcher icon assets

`ic_launcher_source.jpeg` is the original artwork: a finished rounded-square icon tile on a flat
page background.

An adaptive icon needs the tile's backdrop and its artwork as separate layers, so `IconGen.java`
separates them: it locates the tile, models the backdrop as a smooth low-resolution field
(masking off the artwork by brightness and inpainting underneath), then alpha-keys the artwork
against that model. Because the emitted background layer *is* that model, any imperfection in the
keying composites back over a matching colour and disappears.

Regenerate after changing the source:

```
java art/IconGen.java art/ic_launcher_source.jpeg app/src/main/res
```

It writes `ic_launcher_background.png`, `ic_launcher_foreground.png`, `ic_launcher.png` and
`ic_launcher_round.png` into every `mipmap-*dpi` folder, plus `ic_launcher-playstore.png`.
Set `ICONGEN_DEBUG=1` to print the detected bounds.

No monochrome layer is emitted: this artwork is a filled 3D object, so its silhouette reads as a
blob. Launchers fall back to the full-colour icon, which looks far better than a bad themed one.
