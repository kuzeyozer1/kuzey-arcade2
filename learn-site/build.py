#!/usr/bin/env python3
"""Builds the Kuzey Learn site (learn.kuzeyarcade.fun) from this repo's learning pages.

Only study tools go in: no games, no links to games, no coins. The kuzey-learn repo runs
this every day with GitHub Actions and publishes the output to GitHub Pages.

    python3 learn-site/build.py OUT_DIR
"""
import re, shutil, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
HERE = Path(__file__).resolve().parent
DOMAIN = 'learn.kuzeyarcade.fun'

# Whole folders (each is a self-contained app)
DIRS = ['learn', 'english', 'reader', 'bookclub', 'fll', 'icons']
# Single study tools at the repo root (they share lab.css)
PAGES = ['mathgym.html', 'typing.html', 'cards.html', 'elements.html', 'flags.html', 'space.html',
         'convert.html', 'timer.html', 'planner.html', 'sosyal.html', 'codes.html']
# Shared scripts the apps above load (account sync only, no arcade bar)
SHARED = ['lab.css', 'account.js', 'hub.js', 'supabase.js', 'lang.js']

def patch(text, rel):
    """Make a copied page fit the learning site."""
    text = text.replace('← ARCADE', '← KUZEY LEARN').replace('← Arcade', '← Kuzey Learn')
    text = text.replace('<meta name="apple-mobile-web-app-title" content="Kuzey Arcade">',
                        '<meta name="apple-mobile-web-app-title" content="Kuzey Learn">')
    if rel == 'learn/index.html':
        text = text.replace("tap ☁️ on the Kuzey Arcade home page.",
                            "sharing to the gallery works on kuzeyarcade.fun/learn/.")
    if rel == 'fll/index.html':
        text = text.replace("const APP_URL='https://kuzeyarcade.fun/fll/';",
                            "const APP_URL='https://" + DOMAIN + "/fll/';")
    return text

def main(out):
    out = Path(out)
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    for d in DIRS:
        shutil.copytree(ROOT / d, out / d)
    for f in PAGES + SHARED:
        shutil.copy2(ROOT / f, out / f)
    # the learning site's own home page, manifest, icons and domain
    for f in ['index.html', 'manifest.webmanifest', 'robots.txt']:
        shutil.copy2(HERE / f, out / f)
    shutil.copytree(HERE / 'icons', out / 'icons', dirs_exist_ok=True)
    (out / 'CNAME').write_text(DOMAIN + '\n')
    (out / '.nojekyll').write_text('')
    for p in out.rglob('*'):
        if p.suffix in ('.html', '.js') and p.is_file():
            rel = p.relative_to(out).as_posix()
            if rel in ('index.html', 'account.js', 'hub.js', 'supabase.js', 'lang.js'):
                continue
            t = p.read_text(encoding='utf-8')
            n = patch(t, rel)
            if n != t:
                p.write_text(n, encoding='utf-8')
    # the Reader lists Kuzey's own books under the author "Kuzey Arcade": show "Kuzey" here
    for p in (out / 'reader').rglob('*.json'):
        t = p.read_text(encoding='utf-8')
        n = t.replace('"author": "Kuzey Arcade"', '"author": "Kuzey"').replace('"author":"Kuzey Arcade"', '"author":"Kuzey"')
        if n != t:
            p.write_text(n, encoding='utf-8')
    # safety check: no page may link to a game
    games = {g.name for g in ROOT.glob('*.html')} - set(PAGES) - {'index.html', 'supabase-setup.html'}
    bad = []
    for p in out.rglob('*.html'):
        t = p.read_text(encoding='utf-8')
        for g in games:
            if re.search(r'href=["\'](\.\./|\./)?' + re.escape(g), t):
                bad.append(f'{p.relative_to(out)} -> {g}')
    if bad:
        sys.exit('Game links found:\n' + '\n'.join(bad))
    print('Built', out, '-', sum(1 for _ in out.rglob('*') if _.is_file()), 'files')

if __name__ == '__main__':
    main(sys.argv[1] if len(sys.argv) > 1 else ROOT / '_learn')
