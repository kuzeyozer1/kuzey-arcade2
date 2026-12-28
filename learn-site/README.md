# Kuzey Learn (learn.kuzeyarcade.fun)

A separate address with only the study tools from this repo: no games, no coins, no links to games.
It exists so it can honestly be listed as **Education** by school web filters, while the arcade
itself stays in the Games category.

- `build.py` copies the learning pages listed at its top into one folder, swaps "← Arcade" back
  links for "← Kuzey Learn", adds this folder's home page, manifest and book icons, and fails if
  any page links to a game.
- The `kuzey-learn` repo runs `publish-workflow.yml` every day (and when run by hand) and serves
  the result on GitHub Pages at learn.kuzeyarcade.fun.
- To add or remove a study tool: edit `DIRS` / `PAGES` in `build.py` and the cards in `index.html`.
  Never add a game, or a page that links to one.

Test locally: `python3 learn-site/build.py /tmp/learn && python3 -m http.server -d /tmp/learn`
