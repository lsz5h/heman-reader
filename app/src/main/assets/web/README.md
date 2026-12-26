# Local-only web sources

This source repository intentionally does **not** contain the third-party web bundles used by the JM and Pixiv source tabs.

At runtime the app expects:

```
jm/      prepared JMComic3 web bundle (index.html, static/, images/, …)
pixiv/   Pixiv Viewer 1.6 web distribution (index.html, js/, css/, img/, …)
```

Create them locally with `scripts/prepare_web_assets.py` after reading `docs/BUILDING.md` and `THIRD_PARTY_NOTICES.md`.

Both subdirectories are git-ignored. Do not commit them unless you have confirmed the right to redistribute the material and updated the project licences/notices accordingly.
