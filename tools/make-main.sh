#!/bin/sh
# Makes the main page, site/index.html, from the beta page, so that the two always say the same. Run after each change of site/beta.
# The APK is not copied: the main page links to the one in /beta.
set -e
cd "$(dirname "$0")/.."
python3 - <<'P'
def make(src, dst, *pairs):
    s = open(src).read()
    for a, b in pairs:
        assert a in s, (src, a)
        s = s.replace(a, b)
    open(dst, 'w').write(s)
make('site/beta/index.html', 'site/index.html',
    ('<title>Liuku beta', '<title>Liuku'), ('../tilvik.svg', 'tilvik.svg'), ('../samtaka.png', 'samtaka.png'), ('../demo/', 'demo/'), ('../midi/', 'midi/'), ('../video/', 'video/'), ('../controllers/', 'controllers/'), ('href="Liuku-', 'href="beta/Liuku-'), ('https://samtaka.app/beta/', 'https://samtaka.app/'))
make('site/beta/privacy.html', 'site/privacy.html',
    ('<title>Liuku beta', '<title>Liuku'), ('../tilvik.svg', 'tilvik.svg'), ('../demo/', 'demo/'), ('href="index.html"', 'href="./"'))
P
