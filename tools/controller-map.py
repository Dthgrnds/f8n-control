#!/usr/bin/env python3
"""Makes docs/design-brief/controllers.html and controllers.csv: what each control on each MIDI controller does.
The MIDI numbers come from the app itself: run `./gradlew :core:test` first, which writes core/build/controllers.csv.
The names of the physical controls are written here. It stops if a function in the app is missing here, or the other way round."""
import csv, html, os, sys
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))

# key, heading, what it does, its light
F = [
 ('FADER', 'Level', 'Sets the channel\'s fader', 'None. A motor fader moves by itself to the recorder\'s level'),
 ('PAN', 'Pan', 'Places the channel between left and right', 'None. Lamp rings are not used'),
 ('TRIM', 'Trim', 'Sets the input gain', 'None'),
 ('ARM', 'Arm', 'Chooses whether the channel is recorded. Locked during a take', 'Lit: armed'),
 ('PFL', 'PFL', 'Listens to this channel alone', 'Lit: listening'),
 ('MUTE', 'Mute', 'Takes the fader to zero, and back at the next press', 'Lit: muted'),
 ('OPEN', 'Open channel', 'Opens the channel large on the phone', 'Lit: 48 V is on. Blinking: the real fader is out of step with the recorder'),
 ('REC', 'REC', 'Starts a take', 'Lit: recording'),
 ('STOP', 'STOP', 'Stops at once, without holding as on the phone', 'Lit: stopped'),
 ('PLAY', 'PLAY', 'Plays the last take. Does nothing during a take', 'Lit: playing'),
 ('SKIP', '<< and >>', 'Back and forward. Does nothing during a take', 'None'),
 ('KNOBS', 'Knob switch', 'Up: the knobs set trim. Down: they set pan again', 'None'),
]
KEYS = [f[0] for f in F]
T5 = dict(REC='REC', STOP='STOP', PLAY='PLAY', SKIP='<< and >>')
UPDOWN = '?Mackie "Up" and "Down"'
AFTER = 'Same knobs, after Up'
def mackie(**more): return {**dict(FADER='Motor faders', PAN='Knobs', TRIM=AFTER, ARM='REC on each strip', PFL='SOLO', MUTE='MUTE', OPEN='SEL', KNOBS=UPDOWN), **T5, **more}
# A "?" first: the function is there, but the print or place on the real unit has not been confirmed.
# missing: functions in the layout that the unit has no control for.
C = {
 'M-VAVE SMC-Mixer': dict(setup='As it is', d=dict(FADER='Faders', PAN='Knobs', TRIM=AFTER, ARM='?Button row 1 (Mackie\'s REC)', PFL='?Button row 2 (Mackie\'s SOLO)', MUTE='M', OPEN='Square button', REC='?REC', STOP='?STOP', PLAY='?PLAY', SKIP='?Arrow buttons, left and right: two pairs do the same', KNOBS='?Arrow buttons, up and down'),
   note='The only one tried with the app: faders and arrow buttons work. Take the print from a photo of the real unit.', sure='Tried'),
 'Akai MIDImix': dict(setup='As it is', d=dict(FADER='Faders 1-8', PAN='Bottom knobs', TRIM='Top knobs', ARM='REC ARM', PFL='Hold SOLO and press MUTE', MUTE='MUTE'),
   note='Unused: middle knobs, master fader, BANK, SEND ALL. No REC or STOP: the user can teach two buttons.', sure='High'),
 'Korg nanoKONTROL': dict(setup='Scene 1', d=dict(FADER='Faders 1-8', PAN='Knobs 1-8', ARM='Lower button', PFL='Upper button', **T5),
   note='Unused: the ninth strip. Whether its lights follow the app is not known.', sure='High'),
 'Korg nanoKONTROL2': dict(setup='CC mode: hold SET MARKER and CYCLE while plugging in', d=dict(FADER='Faders', PAN='Knobs', ARM='R', PFL='S', MUTE='M', **T5),
   note='Unused: TRACK, CYCLE and MARKER buttons. Lights need LED mode "External" in Korg\'s editor.', sure='High'),
 'Samson Graphite MF8': dict(setup='Preset 1', d=dict(FADER='Faders 1-8', PAN='Channel knobs', ARM='REC', PFL='SOLO/MUTE', MUTE='SHIFT, then SOLO/MUTE', **T5), missing=['OPEN', 'KNOBS'],
   note='SOLO and MUTE share one button, lit red for solo and green for mute. Unused: crossfader, master knob, < and >, function buttons.', sure='Medium'),
 'Novation Launch Control': dict(setup='Factory template 1', d=dict(FADER='Lower knobs', PAN='Upper knobs', ARM='Pads 1-8'), note='It has no faders: the lower knobs set the level. No REC or STOP.', sure='Medium'),
 'Novation Launch Control XL': dict(setup='Factory template 1', d=dict(FADER='Faders', PAN='Bottom knobs', TRIM='Top knobs', ARM='Upper button row', MUTE='Lower button row'),
   note='The MK2 should be the same. Unused: middle knobs, buttons at the right. No REC or STOP.', sure='High'),
 'Novation Launch Control 3': dict(setup='A custom mode with factory settings', d=dict(FADER='Lower knobs', PAN='Upper knobs', ARM='Button row'), note='It has no faders. The app does not set its lights. No REC or STOP.', lights=False, sure='Low'),
 'Novation Launch Control XL 3': dict(setup='A custom mode with factory settings', d=dict(FADER='Faders', PAN='Bottom knobs', TRIM='Top knobs', ARM='Upper button row', MUTE='Lower button row'),
   note='Unused: middle knobs, and all buttons at the left, also its REC and PLAY. The app does not set its lights.', lights=False, sure='High'),
 'Behringer X-Touch': dict(setup='MC mode over USB: hold SELECT on channel 1 at power-on', d=mackie(ARM='REC', OPEN='SELECT', KNOBS='Arrow keys up and down'), note='Unused: master fader, jog wheel, displays, all other buttons.', sure='Medium'),
 'Behringer X-Touch Compact': dict(setup='MC mode: hold MC at power-on', d=mackie(ARM='?Mackie\'s REC', PFL='?SOLO', MUTE='?MUTE', OPEN='SELECT', PAN='Knobs above the faders', TRIM='', KNOBS='', SKIP='<< and >>'), missing=['KNOBS'], note='Unused: the ninth fader. The three buttons above each fader do arm, PFL and mute. Which is which has to be checked.', sure='Medium'),
 'Behringer X-Touch Mini': dict(setup='MC mode: hold MC while plugging in', d=dict(FADER='Knobs 1-8', ARM='Upper buttons 1-8', PFL='Press a knob', REC='Lower button 8', STOP='Lower button 6', PLAY='Lower button 7', SKIP='Lower buttons 3 and 4'),
   note='It has one fader only, so the knobs set the level. Unused: the fader, lower buttons 1, 2 and 5, layers A and B. PFL has no light.', sure='Medium'),
 'Akai APC40': dict(setup='As it is', d=dict(FADER='Track faders 1-8', PAN='Track control knobs', ARM='RECORD ARM', PFL='SOLO/CUE', MUTE='ACTIVATOR', OPEN='TRACK SELECTION', REC='REC', STOP='STOP', PLAY='PLAY'),
   note='Unused: clip grid, device knobs, master fader, crossfader.', sure='High'),
 'Akai APC40 mkII': dict(setup='As it is', d=dict(FADER='Track faders 1-8', PAN='Top knobs', ARM='Record arm', PFL='S', MUTE='Number buttons 1-8', OPEN='TRACK SELECT', REC='RECORD', STOP='STOP ALL CLIPS', PLAY='PLAY'),
   note='It has no STOP, so STOP ALL CLIPS stops the take. Show this clearly. Unused: clip grid, device knobs, master fader, crossfader.', sure='High'),
 'Icon P1-M': dict(setup='DAW 1, set up as Mackie Control', d=mackie(ARM='REC', SKIP='REWIND and FAST FORWARD'), note='Unused: jog wheel, BANK, FLIP, touch screen.', sure='Medium'),
 'Icon V1-M and V1-X': dict(setup='DAW 1, set up as Mackie Control', d=mackie(ARM='REC', REC='?REC, V1-M only', STOP='?STOP, V1-M only', PLAY='?PLAY, V1-M only', SKIP='?<< and >>, V1-M only', KNOBS='?Mackie "Up" and "Down", V1-M only'), note='Two units. The V1-X alone has only the eight strips: no REC or STOP.', sure='Medium'),
 'PreSonus FaderPort 8': dict(setup='MCU mode: hold the first two SELECT buttons at power-on', d=mackie(PAN='', TRIM='', KNOBS='', ARM='?Mackie\'s REC', OPEN='SELECT'), missing=['PAN', 'KNOBS'], note='No knob on each strip, so no pan or trim.', sure='Medium'),
 'PreSonus FaderPort 16': dict(setup='MCU mode: hold the first two SELECT buttons at power-on', d=mackie(FADER='Motor faders 1-8', PAN='', TRIM='', KNOBS='', ARM='?Mackie\'s REC', OPEN='SELECT'), missing=['PAN', 'KNOBS'], note='Strips 9-16 are not used. No knob on each strip.', sure='Medium'),
 'PreSonus FaderPort (2018)': dict(setup='MCU mode: hold NEXT at power-on, then press MUTE', d=mackie(FADER='The one motor fader: channel 1', PAN='', TRIM='', KNOBS='', ARM='?Arm button: channel 1', PFL='?SOLO: channel 1', MUTE='?MUTE: channel 1', OPEN=''), missing=['PAN', 'KNOBS', 'OPEN'], note='Controls channel 1 only.', sure='Medium'),
 'midiplus UP': dict(setup='MCU mode: hold F1 and F2 at power-on, then choose MCU', d=mackie(ARM='?Mackie\'s REC', OPEN='Select'), note='Each strip has Solo, Mute and Select. It may have no arm button: midiplus names none.', sure='Medium'),
 'Asparion D700 FT': dict(setup='A Mackie Control preset, from the list that came with it', d=mackie(ARM='?Mackie\'s REC', PFL='Solo', MUTE='?Mute', OPEN='Select', REC='?Depends on the preset', STOP='?Depends on the preset', PLAY='?Depends on the preset', SKIP='?Depends on the preset', KNOBS='?Depends on the preset'), note='The units can be combined in many ways. Ask the owner for a photo before drawing it.', sure='Medium'),
 'Studiologic SL Mixface': dict(setup='DAW mode over USB, type "Ableton Live"', d=mackie(FADER='Sliders 1-8', TRIM='', KNOBS='', ARM='Strip button, in Rec mode', PFL='Strip button, in Solo mode', MUTE='Strip button, in Mute mode', OPEN='Strip button, in Select mode'), missing=['KNOBS'],
   note='One button below each slider. Four mode buttons at the right choose what the eight do: Rec, Mute, Solo or Select. Unused: the ninth slider, the main knob.', sure='Medium'),
}
SURE = {'Tried': 'Tried with the app', 'High': 'Two sources, or the maker\'s own numbers', 'Medium': 'Maker\'s manual or one source', 'Low': 'Partly assumed'}
STRIP = {'FADER', 'PAN', 'TRIM', 'ARM', 'PFL', 'MUTE', 'OPEN'}
MERGE = {'BACK': 'SKIP', 'AHEAD': 'SKIP', 'KNOBS_TRIM': 'KNOBS', 'KNOBS_PAN': 'KNOBS'}

midi, motors = {}, {}
for r in csv.DictReader(open('core/build/controllers.csv')):
    midi.setdefault(r['controller'], {}).setdefault(MERGE.get(r['function'], r['function']), []).append((int(r['strip'] or 0), r['message'], int(r['channel']), int(r['number'])))
    motors[r['controller']] = r['motors'] == 'true'
bad = []
if list(midi) != list(C): bad.append(f'controllers differ: {set(midi) ^ set(C) or "order"}')
for c, x in C.items():
    x['d'] = {k: v for k, v in x['d'].items() if v}
    have, said = set(midi.get(c, {})), set(x['d']) | set(x.get('missing', []))
    if x['d'].get('TRIM') == AFTER: said.discard('TRIM')
    if have != said: bad.append(f'{c}: {have ^ said}')
    if set(x['d']) & set(x.get('missing', [])): bad.append(f'{c}: both there and missing')
    if motors.get(c) != ('otor' in x['d']['FADER']): bad.append(f'{c}: motors')
if bad: sys.exit('\n'.join(bad))

def span(n):
    out, i = [], 0
    while i < len(n):
        j = i
        while j + 1 < len(n) and n[j + 1] == n[j] + 1: j += 1
        out.append(str(n[i]) if i == j else f'{n[i]}-{n[j]}'); i = j + 1
    return ', '.join(out)
def message(c, k):
    u = midi[c].get(k)
    if not u: return 'As pan, after the knob switch' if k == 'TRIM' else ''
    kind = {'BEND': 'Pitch Bend', 'CC': 'CC', 'NOTE': 'Note'}[u[0][1]]
    ch, n = [a[2] for a in u], [a[3] for a in u]
    if kind == 'Pitch Bend': return f'Pitch Bend, channels {span(ch)}'
    if len(set(ch)) > 1: return f'{kind} {span(sorted(set(n)))}, channels {span(ch)}'
    return f'{kind} {span(n if k in STRIP else sorted(n))}, channel {ch[0]}'
def light(c, k):
    x, text = C[c], next(f[3] for f in F if f[0] == k)
    if k in ('FADER',): return 'Moves by itself' if motors[c] else ''
    if text.startswith('None') or x.get('lights') is False: return ''
    if c == 'Behringer X-Touch Mini' and k == 'PFL' or c == 'Akai MIDImix' and k == 'PFL': return ''
    return text
e = html.escape
head = {f[0]: f[1] for f in F}

with open('docs/design-brief/controllers.csv', 'w', newline='', encoding='utf-8-sig') as f:
    w = csv.writer(f); w.writerow(['Controller', 'Function', 'Control on the unit', 'Check against a photo', 'Per channel', 'Light', 'MIDI message', 'Set-up', 'Certainty', 'Note'])
    for c, x in C.items():
        for k in KEYS:
            v = x['d'].get(k)
            w.writerow([c, head[k], v.lstrip('?') if v else 'Not available', 'Yes' if v and v[0] == '?' else '', 'Yes' if k in STRIP else '', light(c, k) if v else '', message(c, k) if v else '', x['setup'], x['sure'], x['note']])

def cell(x, k):
    v = x['d'].get(k)
    if not v: return '<td class="no">–</td>'
    return f'<td class="ask">{e(v[1:])}</td>' if v[0] == '?' else f'<td>{e(v)}</td>'
slug = lambda c: ''.join(a if a.isalnum() else '-' for a in c.lower()).strip('-').replace('--', '-')
ask = sum(v[0] == '?' for x in C.values() for v in x['d'].values())
matrix = ''.join(f'<tr><th class="name" scope="row"><a href="#{slug(c)}">{e(c)}</a></th>' + ''.join(cell(x, k) for k in KEYS) + '</tr>' for c, x in C.items())
funcs = ''.join(f'<tr><th scope="row">{e(t)}</th><td>{"One per channel" if k in STRIP else "One"}</td><td>{e(d)}</td><td>{e(l)}</td></tr>' for k, t, d, l in F)
each = ''.join(f'''<section id="{slug(c)}"><h3>{e(c)}</h3><p>{e(x["note"])}</p><p class="meta"><b>Set-up:</b> {e(x["setup"])}. <b>Certainty:</b> {e(SURE[x["sure"]].lower())}.{" <b>Lights:</b> not set by the app." if x.get("lights") is False else ""}</p>
<div class="scroll"><table><thead><tr><th>Function</th><th>Control on the unit</th><th>Light or movement</th><th>MIDI message</th></tr></thead><tbody>''' + ''.join(
    f'<tr><th scope="row">{e(head[k])}</th>{cell(x, k)}<td>{e(light(c, k))}</td><td>{e(message(c, k))}</td></tr>' for k in KEYS if x['d'].get(k)) + f'''</tbody></table></div>
<p class="meta"><b>Not available:</b> {e(", ".join(head[k] for k in KEYS if not x["d"].get(k)) or "nothing, it has all functions")}.</p></section>''' for c, x in C.items())
open('docs/design-brief/controllers.html', 'w', encoding='utf-8').write(f'''<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><title>Liuku controller map</title>
<meta name="claude:search" content="Reference tables for a graphic designer: which fader, knob and button on each of {len(C)} MIDI controllers does what in Liuku, a remote control app for field recorders. One overview table, then a table for each controller with lights and MIDI messages. Control map, MIDI mapping chart, key assignments.">
<meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex">
<style>
:root{{color-scheme:light dark;--bg:light-dark(#fff,#101113);--ink:light-dark(#101113,#f1f2f4);--soft:light-dark(#555b64,#a9b0ba);--line:light-dark(#cfd3d9,#3a3f47);--zone:light-dark(#f2f2f0,#1a1c1f);--ask:light-dark(#ffe08a,#5c4708)}}
:root[data-theme=light]{{color-scheme:light}}:root[data-theme=dark]{{color-scheme:dark}}
*{{box-sizing:border-box;min-width:0}}
body{{margin:0;background:var(--bg);color:var(--ink);font:16px/1.5 Roboto,system-ui,sans-serif;overflow-x:clip}}
.band{{padding:clamp(28px,4vw,52px) max(16px,calc((100vw - 1400px)/2))}}.zone{{background:var(--zone)}}
h1{{font-size:clamp(32px,5vw,48px);line-height:1.05;margin:0 0 14px;letter-spacing:-.02em}}h2{{font-size:28px;line-height:1.15;margin:0 0 12px}}h3{{font-size:21px;margin:0 0 6px}}
p,li{{max-width:72ch}}p{{margin:0 0 10px}}ul{{padding-left:22px;margin:0}}li{{margin-bottom:5px}}a{{color:inherit;text-underline-offset:3px}}a:focus-visible,.scroll:focus-visible{{outline:3px solid #4c9bff;outline-offset:2px}}
.scroll{{overflow-x:auto}}table{{border-collapse:collapse;width:100%;font-size:14px;line-height:1.35}}th,td{{text-align:left;vertical-align:top;border-bottom:1px solid var(--line);padding:9px 12px 9px 8px}}thead th{{color:var(--soft)}}
#all table{{min-width:1500px}}#all .name{{position:sticky;left:0;width:150px;background:var(--bg);border-right:1px solid var(--line)}}
.ask,mark{{background:var(--ask);color:inherit}}mark{{padding:1px 5px}}.no{{color:var(--soft)}}
.each{{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,560px),1fr));gap:44px 48px;margin-top:24px}}section section{{scroll-margin-top:16px}}.meta{{font-size:14px;color:var(--soft);margin-top:8px}}
@media(max-width:600px){{#all .name{{width:112px}}}}
</style></head><body>
<header class="band zone"><h1>Liuku controller map</h1>
<p>What each fader, knob and button does in Liuku 0.9.0, on {len(C)} MIDI controllers. Made for drawing one picture of each.</p>
<ul><li>Strips 1 to 8, from left to right, are channels 1 to 8. With a Zoom F6, only the first 6 do anything.</li>
<li>Any control not listed for a unit does nothing in the app, so draw it dimmed.</li>
<li><mark>Yellow</mark> means: the function is there, but its print or place on the unit is not confirmed. Check a photo from the maker. There are {ask} of these.</li>
<li>The tables say what each control does, not its exact place. Take proportions and the order of the buttons from photos.</li>
<li>Only the M-VAVE SMC-Mixer has been tried with the app. The other {len(C) - 1} come from manuals and public sources.</li></ul></header>
<section class="band" id="all"><h2>All controllers</h2><p>A dash means that the unit has no control for it. Choose a name for lights and details.</p>
<div class="scroll" tabindex="0" role="region" aria-label="All controllers"><table><thead><tr><th class="name">Controller</th>{"".join(f"<th>{e(f[1])}</th>" for f in F)}</tr></thead><tbody>{matrix}</tbody></table></div></section>
<section class="band zone" id="functions"><h2>What the functions do</h2><div class="scroll"><table><thead><tr><th>Function</th><th>How many</th><th>What it does</th><th>Light or movement on the unit</th></tr></thead><tbody>{funcs}</tbody></table></div></section>
<section class="band" id="each"><h2>Each controller</h2><div class="each">{each}</div></section>
</body></html>
''')
print(len(C), 'controllers,', ask, 'to check against photos')
