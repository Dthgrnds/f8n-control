#!/usr/bin/env python3
"""Makes site/controllers/index.html from docs/design-brief/controllers.csv. Use: make-controllers.py <project dir> [<site dir>]
The drawings are site/midi/<id>.svg. The id is in the address: /controllers/#akai-midimix"""
import csv,re,sys,os
from html import escape as E
root=sys.argv[1]; site=sys.argv[2] if len(sys.argv)>2 else root+'/site'
rows=list(csv.DictReader(open(root+'/docs/design-brief/controllers.csv',encoding='utf-8-sig')))
slug=lambda n:re.sub(r'[^a-z0-9]+','-',n.lower()).strip('-')
names=list(dict.fromkeys(r['Controller'] for r in rows)); T={n:{r['Function']:r for r in rows if r['Controller']==n and r['Control on the unit'] not in ('','–','Not available')} for n in names}
F=['Level','Pan','Trim','Arm','PFL','Mute','Open channel','REC','STOP','PLAY','<< and >>','Knob switch']
WHAT={'Level':'Channel level','Pan':'Pan','Trim':'Trim (input gain)','Arm':'Arm the channel for recording','PFL':'PFL: listen to one channel alone','Mute':'Mute','Open channel':'Open the channel on the phone','REC':'Start recording','STOP':'Stop recording','PLAY':'Play the last take','<< and >>':'Earlier or later take','Knob switch':'Switch the knobs between pan and trim'}
SETUP={ # what to do, in words for the owner
'M-VAVE SMC-Mixer':'Put it in DAW mode: hold Shift and press the left arrow.','Akai MIDImix':'Nothing to set. Plug it in.','Korg nanoKONTROL':'Choose scene 1.',
'Korg nanoKONTROL2':'Put it in CC mode: hold SET MARKER and CYCLE while you plug it in.','Samson Graphite MF8':'Choose preset 1 (Mackie Control).',
'Novation Launch Control':'Choose factory template 1.','Novation Launch Control XL':'Choose factory template 1.','Novation Launch Control 3':'Use a custom mode with factory settings.','Novation Launch Control XL 3':'Use a custom mode with factory settings.',
'Behringer X-Touch':'Set it to Mackie Control (MC) over USB: hold SELECT on channel 1 while you turn it on.','Behringer X-Touch Compact':'Hold MC while you turn it on, until MC MODE is lit.','Behringer X-Touch Mini':'Hold MC while you plug it in, until MC MODE is lit.',
'Akai APC40':'Nothing to set. Liuku controls its lights until you unplug it.','Akai APC40 mkII':'Nothing to set. Liuku controls its lights until you unplug it.',
'Icon P1-M':'Press DAW 1 on it, set up as Mackie Control.','Icon V1-M and V1-X':'Press DAW 1 on it, set up as Mackie Control.',
'PreSonus FaderPort 8':'Hold the first two SELECT buttons while you turn it on, and choose MCU.','PreSonus FaderPort 16':'Hold the first two SELECT buttons while you turn it on, and choose MCU.','PreSonus FaderPort (2018)':'Hold NEXT while you turn it on, then press MUTE to choose MCU.',
'midiplus UP':'Hold F1 and F2 while you turn it on, and choose MCU.','Asparion D700 FT':'Choose a Mackie Control preset on it. The list of presets came with the controller.','Studiologic SL Mixface':'Use DAW mode over USB. Under DAW Port and Type, choose Ableton Live as type.'}
NORS='It has no REC or STOP. Use the phone for them, or teach Liuku two other buttons.'
NOTE={
'M-VAVE SMC-Mixer':['Tried with Liuku: the faders and the arrow buttons.'],
'Akai MIDImix':[NORS,'Not used: middle knobs, master fader, BANK and SEND ALL.'],
'Korg nanoKONTROL':['This is the first model. Not used: the ninth strip.','We do not know yet if its lights follow Liuku.'],
'Korg nanoKONTROL2':["For the lights, set LED mode to External in Korg's editor.",'Not used: TRACK, CYCLE and MARKER buttons.'],
'Samson Graphite MF8':['SOLO and MUTE share one button. It is red for PFL and green for mute.','Not used: crossfader, master knob, < and >, and the function buttons.'],
'Novation Launch Control':['It has no faders, so the lower knobs set the level.',NORS],
'Novation Launch Control XL':['The MK2 should work the same way.',NORS,'Not used: middle knobs, and the buttons at the right.'],
'Novation Launch Control 3':['It has no faders, so the lower knobs set the level.',NORS,'Liuku does not set its lights.'],
'Novation Launch Control XL 3':['Its own REC and PLAY buttons do nothing in Liuku. Use the phone for REC and STOP, or teach Liuku two other buttons.','Liuku does not set its lights.','Not used: middle knobs, and all buttons at the left.'],
'Behringer X-Touch':['Not used: master fader, jog wheel, displays and all other buttons.'],
'Behringer X-Touch Compact':['The three buttons above each fader are arm, PFL and mute. We do not know yet which is which.','Not used: the ninth fader.'],
'Behringer X-Touch Mini':['It has only one fader, so the knobs set the level.','There is no light for PFL.','Not used: the fader, lower buttons 1, 2 and 5, and layers A and B.'],
'Akai APC40':['Not used: clip grid, device knobs, master fader and crossfader.'],
'Akai APC40 mkII':['<b>It has no STOP button, so STOP ALL CLIPS stops the recording.</b>','Not used: clip grid, device knobs, master fader and crossfader.'],
'Icon P1-M':['Not used: jog wheel, BANK, FLIP and the touch screen.'],
'Icon V1-M and V1-X':['Two units. The V1-X alone has only the eight strips, so it has no REC or STOP.'],
'PreSonus FaderPort 8':['It has no knob on each strip, so there is no pan or trim.'],
'PreSonus FaderPort 16':['Faders 1 to 8 are used. Strips 9 to 16 do nothing.','It has no knob on each strip, so there is no pan or trim.'],
'PreSonus FaderPort (2018)':['<b>It controls channel 1 only.</b>','The first FaderPort, from before 2018, does not work with this layout.'],
'midiplus UP':['You may have to choose its layout by hand.','It may have no button for arm.'],
'Asparion D700 FT':['The units can be combined in many ways. Which buttons you have for REC and STOP depends on your preset.'],
'Studiologic SL Mixface':['One button below each slider. The four mode buttons at the right, Rec, Mute, Solo and Select, choose what the eight do.','Not used: the ninth slider and the main knob.'],
}
SMC={'Arm':'R','PFL':'S','Open channel':'The square button','REC':'The dot, third from the left in the bottom row','STOP':'The second from the left in the bottom row. It has a pause sign or a square, depending on the unit','PLAY':'The triangle, first in the bottom row','<< and >>':'The four buttons to the right of REC','Knob switch':'Up arrow: trim. Down arrow: pan','Trim':'The same knobs, after you press the up arrow'}
NC='<small>Not confirmed</small>'
def control(n,f):
    r=T[n][f]; c=r['Control on the unit']; ask=r['Check against a photo']=='Yes'
    if n=='M-VAVE SMC-Mixer': return E(SMC.get(f,c))
    c=c.replace('Same knobs, after Up','The same knobs, after you press Up')
    c={"Mackie's REC":'The arm button','Mackie "Up" and "Down"':'Up: trim. Down: pan','Mackie "Up" and "Down", V1-M only':'Up: trim. Down: pan. V1-M only','Arrow keys up and down':'Arrow up: trim. Arrow down: pan','The one motor fader: channel 1':'The fader, channel 1 only'}.get(c,c)
    c=re.sub(r': channel 1$',', channel 1 only',c)
    c=re.sub(r'(\d)-(\d)',r'\1 to \2',c)
    return E(c)+(' '+NC if ask else '')
def picture(n):
    """The drawings are in site/midi, which also has a page where the reader picks a function and sees it on the drawing."""
    ids=['icon-v1-m','icon-v1-x'] if n.startswith('Icon V1') else [slug(n)]; out=''
    for i in ids:
        f=f'{site}/midi/{i}.svg'
        if not os.path.exists(f): continue
        w,h=re.search(r'viewBox="0 0 ([\d.]+) ([\d.]+)"',open(f,encoding='utf-8').read()).groups(); name={'icon-v1-m':'Icon V1-M','icon-v1-x':'Icon V1-X'}.get(i,n)
        out+=f'<figure><a href="../midi/#{i}"><img src="../midi/{i}.svg" width="{w}" height="{h}" loading="lazy" alt="Drawing of the {E(name)}"></a><figcaption>{"<b>"+name+"</b>. " if len(ids)>1 else ""}<a href="../midi/#{i}">Find each control on the drawing</a></figcaption></figure>\n'
    return f'<div class="pics">{out}</div>\n' if len(ids)>1 and out else out
def light(f,motor):
    return {'Arm':'Lit when armed','PFL':'Lit when you listen','Mute':'Lit when muted','Open channel':'Lit when 48 V is on'+('' if motor else '. Blinks when the fader has not met the recorder’s level'),'REC':'Lit when recording','STOP':'Lit when stopped','PLAY':'Lit when playing'}.get(f,'')
def one(n):
    t=T[n]; motor='otor' in t['Level']['Control on the unit']; tried=n.startswith('M-VAVE'); dark=n.startswith('Novation Launch Control') and n.endswith('3')
    out=f'<section class="unit" id="{slug(n)}"><h3>{E(n)}</h3>\n<p class="tags"><b class="{"yes" if tried else ""}">{"Tried with Liuku" if tried else "Not tried yet"}</b>{"<b>Motor faders</b>" if motor else ""}{"<b>No REC or STOP</b>" if "REC" not in t else ""}</p>\n{picture(n)}'
    out+=f'<p class="set"><b>Set it up:</b> {E(SETUP[n])}</p>\n<dl>'
    for f in F:
        if f in t: out+=f'<div><dt>{E(WHAT[f])}</dt><dd>{control(n,f)}</dd></div>'
    out+='</dl>\n'+(f'<p class="miss"><b>Not on this controller:</b> {E(", ".join({"Level":"level","Pan":"pan","Trim":"trim","Mute":"mute","Open channel":"open channel","<< and >>":"earlier and later take","Knob switch":"knob switch"}.get(f,f) for f in F if f not in t and not (f=="Knob switch")))}.</p>\n' if any(f not in t for f in F if f!='Knob switch') else '')
    out+='<ul>'+''.join(f'<li>{x}</li>' for x in NOTE[n])+'</ul>\n'
    out+='<details><summary>Lights and MIDI messages</summary><div class="scroll"><table><thead><tr><th>Function</th><th>Light</th><th>MIDI message</th></tr></thead><tbody>'
    for f in F:
        if f in t:
            l=light(f,motor); l='' if dark or not t[f]['Light'] else l
            out+=f'<tr><th scope="row">{E(WHAT[f].split(":")[0])}</th><td>{"Moves to the recorder’s level" if f=="Level" and motor else l or "–"}</td><td>{E(t[f]["MIDI message"])}</td></tr>'
    return out+'</tbody></table></div></details></section>\n'
MAKERS=['M-VAVE','Akai','Asparion','Behringer','Icon','Korg','midiplus','Novation','PreSonus','Samson','Studiologic']
by={m:[n for n in names if n.startswith(m)] for m in MAKERS}; assert sum(map(len,by.values()))==len(names)
C=[('Level','Level'),('Pan','Pan'),('Trim','Trim'),('Arm','Arm'),('PFL','PFL'),('Mute','Mute'),('REC','REC'),('STOP','STOP'),('PLAY','PLAY')]
def cell(n,f):
    if f not in T[n]: return '<td class="no"><span aria-label="No">–</span></td>'
    if n.startswith('M-VAVE'): return '<td>Yes</td>'
    if n.startswith('Icon V1') and f in ('REC','STOP','PLAY'): return '<td>V1-M</td>'
    return '<td>'+('Maybe' if T[n][f]['Check against a photo']=='Yes' and (n,f) in MAYBE else 'Yes')+'</td>'
MAYBE={('midiplus UP','Arm')}|{('Asparion D700 FT',f) for f in('REC','STOP','PLAY')}
page=open(root+'/site/beta/index.html',encoding='utf-8').read()
logo=re.search(r'<header>(<div>.*?</div>)',page,re.S)[1]
css=''':root{--paper:#f3f1ec;--ink:#0a0a0a;--soft:#444;--brass:#c8a87a;--rule:#d8d4cc}
*{box-sizing:border-box;min-width:0}html{scroll-padding-top:12px}
body{margin:0;color-scheme:light;color:var(--ink);font:16px/1.5 system-ui,sans-serif;overflow-wrap:break-word;background:var(--paper) url("../tilvik.svg") 0 0/180px 208px}
header{display:flex;align-items:center;gap:14px;margin:0 clamp(16px,3vw,32px);padding:16px 0 12px;border-bottom:2px solid var(--ink)}
header div{flex:none;width:47px;text-align:center;font:600 10px/1 system-ui;letter-spacing:.16em;text-indent:.16em;color:#666}
header svg{display:block;color:var(--ink);margin:0 0 6px;width:47px;height:54px;fill:none;stroke:currentColor;stroke-linecap:round;stroke-linejoin:round}
header p{flex:1;margin:0 0 16px;font:700 34px/1 system-ui;letter-spacing:-2px}header p a{color:inherit;text-decoration:none}
.back{margin-bottom:16px;font-weight:600;text-align:right}a{color:inherit;text-underline-offset:3px}:focus-visible{outline:3px solid var(--brass);outline-offset:2px}
main{max-width:850px;margin:0 auto;padding:22px 16px 48px}
h1{margin:0 0 8px;font:700 32px/1.12 system-ui;letter-spacing:-.8px}h2{margin:36px 0 10px;padding-top:16px;border-top:2px solid var(--ink);font:700 26px/1.2 system-ui;letter-spacing:-.5px}h3{margin:0 0 8px;font:700 22px/1.2 system-ui;letter-spacing:-.4px}
p,main>ul,main>ol{max-width:66ch}p{margin:0 0 12px}ul,ol{margin:0 0 12px;padding-left:22px}li{margin-bottom:5px}.lead{font-size:18px}
.jump{display:grid;grid-template-columns:repeat(auto-fill,minmax(min(100%,150px),1fr));gap:14px 24px;max-width:none;padding:0;list-style:none}.jump li{margin:0}.jump b{display:block}.jump a{display:block;padding:5px 0}
.scroll{overflow-x:auto}table{width:100%;border-collapse:collapse;font-size:14px;line-height:1.35}th,td{padding:8px 10px 8px 0;text-align:left;vertical-align:top;border-bottom:1px solid var(--rule)}thead th{border-bottom:1.5px solid var(--ink)}
#which{background:#fff;border:1.5px solid var(--ink);border-radius:10px}#which table{min-width:690px}#which th,#which td{padding-left:12px}#which tbody th{position:sticky;left:0;width:190px;background:#fff;font-weight:600}#which tr:last-child>*{border-bottom:0}.no{color:#767676}
.unit{margin:0 0 20px;padding:20px 20px 12px;background:#fff;border:1.5px solid var(--ink);border-radius:10px}.unit:target{box-shadow:0 0 0 4px var(--brass)}
.tags{display:flex;flex-wrap:wrap;gap:8px;margin:0 0 14px;font-size:14px}.tags b{padding:3px 10px;border:1.5px solid var(--ink);border-radius:14px;font-weight:600;line-height:1.3}.tags .yes{background:var(--ink);color:#fff}
figure{margin:0 0 16px;text-align:center}.unit img{display:block;width:100%;height:auto;max-height:430px;object-fit:contain;margin:0 auto 8px}figcaption{font-size:14px}.pics{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:0 24px;align-items:end}.set{padding:10px 14px;background:var(--paper);border-radius:8px;max-width:none}
dl{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:0 28px;margin:0 0 14px}dl div{padding:8px 0;border-bottom:1px solid var(--rule)}dt{font-size:14px;color:var(--soft)}dd{margin:0;font-weight:600}small{display:inline-block;padding:1px 7px;border-radius:8px;background:#f1e4cd;font-size:13px;font-weight:600}
.miss{font-size:14px;color:var(--soft)}summary{padding:10px 0;font-weight:600;cursor:pointer}
@media(max-width:600px){dl{grid-template-columns:minmax(0,1fr)}.unit{padding:16px 14px 8px}#which tbody th{width:128px}h1{font-size:28px}}'''
body=f'''<header>{logo}<p><a href="../">liuku</a><span class="ipa" style="display:inline-block;white-space:nowrap;margin:0 0 0 10px;font:400 14px/1 system-ui,sans-serif;letter-spacing:0;color:#666" aria-hidden="true">[ˈliu̯ku]</span></p><a class="back" href="../">Back to Liuku</a></header>
<main><h1>MIDI controllers for Liuku</h1>
<p class="lead">Find your controller, and see how to set it up and what each fader, knob and button does.</p>
<p>Liuku 0.9.0 has layouts for {len(names)} controllers. <b>Only the M-VAVE SMC-Mixer has been tried with the app.</b> The others are made from the makers' documents and public lists, so test yours before you use it on a job. The drawings are simplified, so the real unit can look a little different.</p>
<ul class="jump">{''.join(f'<li><b>{m}</b>'+''.join(f'<a href="#{slug(n)}">{E(n[len(m):].strip())}</a>' for n in by[m])+'</li>' for m in MAKERS)}</ul>
<h2>Get started</h2>
<ol><li>Set up the controller as described below. All layouts expect factory settings.</li><li>Plug it into your Android phone with a USB cable.</li><li>Liuku recognises most of them and chooses the layout. If not, tap the gear icon in Liuku, then <b>Teach the controls</b> and choose yours under <b>Ready-made layouts</b>.</li></ol>
<h3>Good to know</h3>
<ul><li><b>STOP on a controller stops the recording at once.</b> You do not have to hold it, as you do on the phone.</li>
<li>Strips 1 to 8 are channels 1 to 8, from left to right. With a Zoom F6, only the first 6 are used.</li>
<li>A fader without a motor does not raise the level until it meets the level on the recorder. This stops the sound from jumping.</li>
<li>Motor faders go to the recorder's levels by themselves when you plug in the controller.</li>
<li>You cannot change which channels are armed during a take. PLAY and the buttons for earlier and later take do nothing during a take.</li>
<li>Does a button work only every second time? Set it to momentary in the maker's editor.</li></ul>
<h2>What each controller can do</h2>
<div class="scroll" id="which" tabindex="0" role="region" aria-label="What each controller can do"><table><thead><tr><th>Controller</th>{''.join(f'<th>{a}</th>' for _,a in C)}</tr></thead><tbody>{''.join(f'<tr><th scope="row"><a href="#{slug(n)}">{E(n)}</a></th>'+''.join(cell(n,f) for f,_ in C)+'</tr>' for m in MAKERS for n in by[m])}</tbody></table></div>
<h2>Each controller</h2>
<p>{NC} means that Liuku has the function, but we have not confirmed which button it is or what is printed on it.</p>
{''.join(one(n) for m in MAKERS for n in by[m])}<h2>Is yours not here?</h2>
<p>You can teach Liuku most USB MIDI controllers. Tap the gear icon, then <b>Teach the controls</b>, tap a function and then use the control you want for it. Nothing reaches the recorder while you teach. You can also change any control in a ready-made layout.</p>
<p>These do not work with the ready-made layouts: nanoKONTROL Studio, X-Touch One, the first FaderPort, and extra units linked to a controller. You can use one controller at a time.</p>
<h2>Help us test</h2>
<p>Do you have one of these? Tell us on <a href="https://discord.gg/vY9xqfrtb" target="_blank" rel="noopener">Discord</a> what works, what does not, and what is printed on the buttons marked {NC}.</p>
<h2>Not affiliated with any brand</h2>
<p>Liuku is an independent app, made by Tilvik. It is not affiliated with, sponsored by or endorsed by Ableton, Akai Professional, Asparion, Behringer, Google, Icon Pro Audio, Korg, Mackie, midiplus, M-VAVE, Novation, PreSonus, Samson, Samsung, Studiologic, Tascam or Zoom. Their names and trademarks belong to them. We use the names only to say which devices Liuku is made for, or may work with.</p>
<p><a href="../">Download Liuku</a></p>
</main>'''
os.makedirs(site+'/controllers',exist_ok=True)
open(site+'/controllers/index.html','w',encoding='utf-8').write(f'<!DOCTYPE html>\n<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">\n<title>MIDI controllers for Liuku</title>\n<meta name="description" content="How to set up your MIDI controller with Liuku, and what each fader, knob and button does.">\n<meta name="robots" content="noindex,nofollow">\n<link rel="icon" href="../demo/liuku.png">\n<style>\n{css}\n</style></head><body>\n{body}\n</body></html>\n')
print('ok',len(names))
