import os,sys
sys.path.insert(0,'../logo')
from fontTools.ttLib import TTFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.boundsPen import BoundsPen
F=TTFont('/mnt/project-files/design-system/polices/allo_round_black.ttf'); GS=F.getGlyphSet(); CM=F.getBestCmap()
INK='#2A1F1A'; PAPER='#FFF9EC'; DPAPER='#17120F'; DINK='#F6EEE2'; PRI='#DD3F1A'; EDGE='#A82C0E'; SUN='#F6B93B'
def glyph(ch):
    g=GS[CM[ord(ch)]]; p=SVGPathPen(GS); g.draw(p); b=BoundsPen(GS); g.draw(b); return p.getCommands(), g.width, b.bounds
def word(text,x,base,size,fill,track=-0.02,repl=None):
    s=size/2048; out=[]; cx=x
    for i,ch in enumerate(text):
        d,w,bb=glyph(ch)
        if repl and i in repl: out.append(repl[i](cx,s,base,w,bb))
        else: out.append(f'<path d="{d}" transform="translate({cx:.2f} {base:.2f}) scale({s:.5f} {-s:.5f})" fill="{fill}"/>')
        cx+=w*s+track*size
    return ''.join(out),cx
def svg(w,h,body,bg=None,defs=''):
    b=f'<rect width="{w}" height="{h}" fill="{bg}"/>' if bg else ''
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}"><defs>{defs}</defs>{b}{body}</svg>\n'
def eye(cx,cy,r,iris,mood,look=(0,0)):
    if mood=='sleep':
        return f'<path d="M{cx-r*0.7} {cy} q{r*0.7} {r*0.6} {r*1.4} 0" stroke="{INK}" stroke-width="{r*0.22}" fill="none" stroke-linecap="round"/>'
    if mood=='joy':
        return f'<path d="M{cx-r*0.7} {cy+r*0.15} q{r*0.7} -{r*0.9} {r*1.4} 0" stroke="{INK}" stroke-width="{r*0.24}" fill="none" stroke-linecap="round"/>'
    lx,ly=look
    o=f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="#fff"/>'
    if iris: o+=f'<circle cx="{cx+lx}" cy="{cy+ly}" r="{r*0.78}" fill="{iris}"/>'
    o+=f'<circle cx="{cx+lx}" cy="{cy+ly}" r="{r*(0.48 if iris else 0.62)}" fill="{INK}"/>'
    o+=f'<circle cx="{cx+lx+r*0.22}" cy="{cy+ly-r*0.26}" r="{r*0.2}" fill="#fff"/><circle cx="{cx+lx-r*0.2}" cy="{cy+ly+r*0.22}" r="{r*0.08}" fill="#fff"/>'
    return o
def mouth(cx,cy,w,mood,color=INK):
    if mood=='joy':
        return f'<path d="M{cx-w/2} {cy} q{w/2} {w*0.9} {w} 0z" fill="{color}"/><path d="M{cx-w*0.25} {cy+w*0.33} q{w*0.25} {w*0.2} {w*0.5} 0" fill="#FF8F7A"/>'
    if mood=='sleep':
        return f'<ellipse cx="{cx}" cy="{cy+w*0.1}" rx="{w*0.12}" ry="{w*0.1}" fill="{color}"/>'
    return f'<path d="M{cx-w/2} {cy} q{w/2} {w*0.45} {w} 0" stroke="{color}" stroke-width="{w*0.16}" fill="none" stroke-linecap="round"/>'
def zzz(x,y,c=INK): return f'<g fill="{c}" font-family="Arial Rounded MT Bold,Arial" font-weight="900"><text x="{x}" y="{y}" font-size="22">z</text><text x="{x+16}" y="{y-16}" font-size="16">z</text></g>'
def sparkle(x,y,s,c):
    return f'<path d="M{x} {y-s} Q{x} {y} {x+s} {y} Q{x} {y} {x} {y+s} Q{x} {y} {x-s} {y} Q{x} {y} {x} {y-s}Z" fill="{c}"/>'

# ---------- 1. TARSIER ----------
FUR='#C98A4E'; FURL='#EFC896'; FURD='#9A6234'; PINK='#F4A994'
def tarsier(mood='idle'):
    o=[]
    o.append(f'<path d="M132 168 q50 6 52 -30 q2 -26 -18 -26" stroke="{FURD}" stroke-width="7" fill="none" stroke-linecap="round"/><circle cx="166" cy="112" r="9" fill="{FURD}"/>')  # tail with tuft
    o.append(f'<ellipse cx="100" cy="160" rx="36" ry="30" fill="{FUR}"/><ellipse cx="100" cy="166" rx="20" ry="18" fill="{FURL}"/>')
    # ears
    for x,s in ((44,-1),(156,1)):
        o.append(f'<ellipse cx="{x}" cy="50" rx="26" ry="30" fill="{FUR}" transform="rotate({s*-18} {x} 50)"/><ellipse cx="{x}" cy="52" rx="15" ry="19" fill="{PINK}" transform="rotate({s*-18} {x} 52)"/>')
    o.append(f'<ellipse cx="100" cy="92" rx="66" ry="58" fill="{FUR}"/><path d="M100 50 q-8 -14 -2 -22 M100 50 q8 -12 14 -16" stroke="{FUR}" stroke-width="6" fill="none" stroke-linecap="round"/>')
    o.append(f'<ellipse cx="100" cy="100" rx="56" ry="44" fill="{FURL}"/>')
    look=(3,2) if mood=='idle' else (0,0)
    o.append(eye(72,92,25,'#F6B93B',mood,look)+eye(128,92,25,'#F6B93B',mood,look))
    o.append(f'<path d="M95 112 q5 5 10 0" fill="{FURD}"/>')
    o.append(mouth(100,124,18 if mood!='joy' else 22,mood))
    o.append(f'<ellipse cx="54" cy="118" rx="8" ry="4.5" fill="{PINK}" opacity=".7"/><ellipse cx="146" cy="118" rx="8" ry="4.5" fill="{PINK}" opacity=".7"/>')
    # hands with long fingers
    if mood=='joy':
        for x,s in ((52,-1),(148,1)):
            o.append(f'<path d="M{100+s*28} 150 L{x+s*8} 128" stroke="{FUR}" stroke-width="12" stroke-linecap="round"/>'
                     + ''.join(f'<circle cx="{x+s*8+dx}" cy="{122+dy}" r="5" fill="{FURL}"/>' for dx,dy in ((-7,-2),(0,-7),(7,-2))))
    else:
        o.append(''.join(f'<circle cx="{86+dx}" cy="{150+dy}" r="5.5" fill="{FURL}"/><circle cx="{114-dx}" cy="{150+dy}" r="5.5" fill="{FURL}"/>' for dx,dy in ((-8,0),(0,-3),(8,0))))
    if mood=='sleep': o.append(zzz(150,36,FURD))
    if mood=='joy': o.append(sparkle(30,110,8,SUN)+sparkle(176,96,6,PRI))
    return ''.join(o)

# ---------- 2. LUCIOLE ----------
NIGHT='#1B2450'; NIGHT2='#2E3577'; BODY='#3B2A5C'; GLOW='#FFD54A'
LDEFS=('<radialGradient id="halo"><stop offset="0" stop-color="#FFE77A" stop-opacity=".9"/><stop offset=".45" stop-color="#FFD54A" stop-opacity=".35"/><stop offset="1" stop-color="#FFD54A" stop-opacity="0"/></radialGradient>')
def luciole(mood='idle'):
    o=[]
    big={'idle':1,'joy':1.35,'sleep':0.7}[mood]
    o.append(f'<circle cx="100" cy="140" r="{62*big}" fill="url(#halo)"/>')
    # wings
    o.append(f'<ellipse cx="62" cy="96" rx="30" ry="18" fill="#E4ECFF" opacity=".75" transform="rotate(-30 62 96)"/><ellipse cx="138" cy="96" rx="30" ry="18" fill="#E4ECFF" opacity=".75" transform="rotate(30 138 96)"/>')
    # glowing abdomen
    o.append(f'<ellipse cx="100" cy="142" rx="30" ry="32" fill="{GLOW if mood!="sleep" else "#E9C356"}"/><path d="M74 128 q26 8 52 0" stroke="#E0A92A" stroke-width="4" fill="none"/><path d="M76 146 q24 8 48 0" stroke="#E0A92A" stroke-width="3.5" fill="none" opacity=".7"/>')
    # head
    o.append(f'<circle cx="100" cy="80" r="40" fill="{BODY}"/>')
    # antennae
    o.append(f'<path d="M86 44 q-6 -22 -24 -24" stroke="{BODY}" stroke-width="5" fill="none" stroke-linecap="round"/><path d="M114 44 q6 -22 24 -24" stroke="{BODY}" stroke-width="5" fill="none" stroke-linecap="round"/><circle cx="60" cy="20" r="7" fill="{GLOW}"/><circle cx="140" cy="20" r="7" fill="{GLOW}"/>')
    o.append(eye(84,80,13,None,mood)+eye(116,80,13,None,mood))
    o.append(mouth(100,100,16,mood,'#fff' if mood!='joy' else INK).replace(f'fill="{INK}"/><path','fill="#fff"/><path') if mood=='joy' else mouth(100,100,16,mood,'#FFE9A8'))
    o.append(f'<ellipse cx="70" cy="96" rx="6" ry="3.5" fill="#FF8FB0" opacity=".6"/><ellipse cx="130" cy="96" rx="6" ry="3.5" fill="#FF8FB0" opacity=".6"/>')
    # little legs
    o.append(f'<path d="M80 168 l-6 10 M100 174 v10 M120 168 l6 10" stroke="{BODY}" stroke-width="4" stroke-linecap="round"/>')
    if mood=='sleep': o.append(zzz(140,60,'#C9D2FF'))
    if mood=='joy': o.append(sparkle(36,140,7,GLOW)+sparkle(168,128,9,GLOW)+sparkle(150,170,5,'#fff'))
    return ''.join(o)

# ---------- 3. AVION EN PAPIER ----------
PAP='#FFFFFF'; PAPS='#F3E7D3'; PAPD='#E2CFB0'; SKY='#5DB5E8'
def avion(mood='idle'):
    o=[]
    if mood=='joy':
        o.append(f'<path d="M18 170 q30 -60 60 -20 q24 30 -10 30 q-30 -6 4 -40" stroke="{PRI}" stroke-width="4" stroke-dasharray="2 10" stroke-linecap="round" fill="none"/>')
    elif mood=='idle':
        o.append(f'<path d="M14 150 q30 10 54 -6" stroke="{PRI}" stroke-width="4" stroke-dasharray="2 10" stroke-linecap="round" fill="none"/>')
    rot={'idle':-8,'joy':-22,'sleep':6}[mood]
    o.append(f'<g transform="rotate({rot} 110 110)">')
    # plane: nose at right (186,100)
    o.append(f'<path d="M186 100 L40 52 L84 112 Z" fill="{PAP}" stroke="{PAPD}" stroke-width="3" stroke-linejoin="round"/>')  # top wing
    o.append(f'<path d="M186 100 L84 112 L70 160 Z" fill="{PAPS}" stroke="{PAPD}" stroke-width="3" stroke-linejoin="round"/>')  # lower wing
    o.append(f'<path d="M186 100 L84 112 L96 132 Z" fill="{PAPD}"/>')  # keel fold
    # face on top wing
    o.append(eye(112,86,9,None,mood)+eye(138,92,9,None,mood))
    o.append(mouth(128,106,12,mood))
    o.append(f'<ellipse cx="100" cy="98" rx="6" ry="3.4" fill="#FF8F7A" opacity=".55"/><ellipse cx="152" cy="104" rx="5" ry="3" fill="#FF8F7A" opacity=".55"/>')
    # stamp on wing
    o.append(f'<rect x="58" y="66" width="18" height="14" rx="2" fill="{PRI}" transform="rotate(18 67 73)"/><rect x="61" y="69" width="12" height="8" rx="1" fill="{SUN}" transform="rotate(18 67 73)"/>')
    o.append('</g>')
    if mood=='sleep': o.append(zzz(150,50,'#6E6259')+f'<path d="M30 176 h150" stroke="{PAPD}" stroke-width="4" stroke-linecap="round"/>')
    if mood=='joy': o.append(sparkle(170,40,8,SUN)+sparkle(40,40,6,PRI))
    return ''.join(o)

# ---------- 4. BULLE ----------
B1='#DD3F1A'; B1D='#A82C0E'
def bulle(mood='idle',col=B1,edge=B1D):
    o=[]
    sq={'idle':(0,0),'joy':(6,-8),'sleep':(-4,6)}[mood]
    rx=70+sq[0]; ry=58-sq[1]*0.5
    def shape(dy,c):
        return (f'<ellipse cx="100" cy="{96+dy}" rx="{rx}" ry="{ry}" fill="{c}"/>'
                f'<path d="M58 {136+dy} Q54 {168+dy} 32 {178+dy} Q74 {178+dy} 92 {150+dy}Z" fill="{c}"/>')
    o.append(shape(8,edge)+shape(0,col))
    o.append(f'<ellipse cx="70" cy="64" rx="16" ry="7" fill="#fff" opacity=".35" transform="rotate(-20 70 64)"/>')
    o.append(eye(80,92,13,None,mood)+eye(120,92,13,None,mood))
    o.append(mouth(100,114,18,mood))
    o.append(f'<ellipse cx="62" cy="112" rx="8" ry="4.5" fill="#FFB199" opacity=".7"/><ellipse cx="138" cy="112" rx="8" ry="4.5" fill="#FFB199" opacity=".7"/>')
    # little feet
    o.append(f'<ellipse cx="110" cy="{160+sq[1]*0.3}" rx="12" ry="7" fill="{edge}"/><ellipse cx="138" cy="{152+sq[1]*0.3}" rx="12" ry="7" fill="{edge}"/>')
    if mood=='joy': o.append(f'<g fill="{SUN}"><rect x="166" y="34" width="8" height="26" rx="4"/><circle cx="170" cy="70" r="5"/></g>'+sparkle(30,52,8,SUN))
    if mood=='sleep': o.append(zzz(160,40,'#6E6259'))
    return ''.join(o)

M={'tarsier':(tarsier,''),'luciole':(luciole,LDEFS),'avion':(avion,''),'bulle':(bulle,'')}
os.makedirs('out',exist_ok=True)
for k,(fn,defs) in M.items():
    for mood in ('idle','joy','sleep'):
        open(f'out/{k}-{mood}.svg','w').write(svg(200,200,fn(mood),defs=defs))

# ---------- ICONS ----------
S=1024
def icon(k):
    if k=='tarsier':
        return svg(S,S,f'<g transform="translate(-28 30) scale(5.4)">{tarsier("idle")}</g>',PRI)
    if k=='luciole':
        trail=f'<path d="M150 230 L640 230 L170 700 L560 700" stroke="{GLOW}" stroke-width="34" stroke-dasharray="4 58" stroke-linecap="round" stroke-linejoin="round" fill="none" opacity=".85"/>'
        stars=''.join(f'<circle cx="{x}" cy="{y}" r="{r}" fill="#fff" opacity=".8"/>' for x,y,r in ((150,170,7),(860,200,9),(900,520,6),(120,820,8),(520,140,5),(800,880,6)))
        return svg(S,S,f'<rect width="{S}" height="{S}" fill="url(#sky)"/>{stars}{trail}<g transform="translate(430 380) scale(3.3)">{luciole("idle")}</g>',None,
                   LDEFS+f'<linearGradient id="sky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{NIGHT}"/><stop offset="1" stop-color="{NIGHT2}"/></linearGradient>')
    if k=='avion':
        return svg(S,S,f'<path d="M120 760 q200 -40 330 -170" stroke="#fff" stroke-width="26" stroke-dasharray="6 54" stroke-linecap="round" fill="none"/><g transform="translate(150 120) scale(4.1)">{avion("idle")[avion("idle").index("<g"):]}</g>',SKY)
    if k=='bulle':
        return svg(S,S,f'<g transform="translate(20 40) scale(4.9)">{bulle("idle")}</g>',PAPER)
for k in M: open(f'out/icon-{k}.svg','w').write(icon(k))

# ---------- LOCKUPS ----------
def lockup(k,dark=False):
    ink=DINK if dark else INK; bg=DPAPER if dark else PAPER
    size=220; base=225; H=300; repl=None; extra=''
    if k=='tarsier':
        def o_eye(cx,s,base,w,bb):
            r=(bb[3]-bb[1])*s/2; c=cx+(bb[0]+bb[2])/2*s; cy=base-(bb[1]+bb[3])/2*s
            return f'<circle cx="{c}" cy="{cy}" r="{r}" fill="{SUN}"/><circle cx="{c}" cy="{cy}" r="{r*0.62}" fill="{ink if not dark else DPAPER}"/><circle cx="{c+r*0.22}" cy="{cy-r*0.25}" r="{r*0.18}" fill="#fff"/>'
        repl={3:o_eye}
    if k=='luciole':
        def i_glow(cx,s,base,w,bb):
            d,_,_=glyph('ı') if ord('ı') in CM else glyph('l')
            stem=f'<rect x="{cx+bb[0]*s}" y="{base-1083*s}" width="{(bb[2]-bb[0])*s}" height="{1083*s}" rx="{(bb[2]-bb[0])*s/2}" fill="{ink}"/>'
            c=cx+(bb[0]+bb[2])/2*s; cy=base-bb[3]*s+18
            return stem+f'<circle cx="{c}" cy="{cy}" r="46" fill="url(#halo)"/><circle cx="{c}" cy="{cy}" r="19" fill="{GLOW}"/>'
        repl={1:i_glow}
    if k=='avion':
        extra=f'<path d="M{0} 0" />'
    if k=='bulle':
        def o_b(cx,s,base,w,bb):
            r=(bb[3]-bb[1])*s/2; c=cx+(bb[0]+bb[2])/2*s; cy=base-(bb[1]+bb[3])/2*s
            return (f'<path d="M{c-r*0.72} {cy+r*0.5} Q{c-r*0.8} {cy+r*0.9} {c-r*1.05} {cy+r*1.1} Q{c-r*0.5} {cy+r*1.12} {c-r*0.2} {cy+r*0.9}Z" fill="{PRI}"/><circle cx="{c}" cy="{cy}" r="{r*1.02}" fill="{PRI}"/>'
                    f'<circle cx="{c-r*0.32}" cy="{cy-r*0.12}" r="{r*0.15}" fill="#fff"/><circle cx="{c+r*0.32}" cy="{cy-r*0.12}" r="{r*0.15}" fill="#fff"/><path d="M{c-r*0.3} {cy+r*0.25} q{r*0.3} {r*0.3} {r*0.6} 0" stroke="#fff" stroke-width="{r*0.13}" fill="none" stroke-linecap="round"/>')
        repl={3:o_b}
    g,end=word('ziko',320,base,size,ink,repl=repl)
    if k=='avion':
        g+=f'<path d="M{end-30} 80 q60 -40 120 -10" stroke="{PRI}" stroke-width="7" stroke-dasharray="2 14" stroke-linecap="round" fill="none"/><g transform="translate({end+70} 20) scale(0.55) rotate(-14 100 100)"><path d="M186 100 L40 52 L84 112 Z" fill="#fff" stroke="#E2CFB0" stroke-width="5" stroke-linejoin="round"/><path d="M186 100 L84 112 L70 160 Z" fill="#F3E7D3" stroke="#E2CFB0" stroke-width="5" stroke-linejoin="round"/></g>'
        end+=150
    W=int(end+40)
    ic=icon(k); inner=ic[ic.index('>')+1:ic.rindex('</svg>')]
    icsv=f'<svg x="30" y="30" width="240" height="240" viewBox="0 0 {S} {S}"><clipPath id="c{k}{dark}"><rect width="{S}" height="{S}" rx="230"/></clipPath><g clip-path="url(#c{k}{dark})">{inner}</g>{'<rect x="6" y="6" width="1012" height="1012" rx="226" fill="none" stroke="#E9DFCB" stroke-width="12"/>' if k=='bulle' and not dark else ''}</svg>'
    return svg(W,H,icsv+g,bg,defs=LDEFS if k!='luciole' else '')
for k in M:
    open(f'out/lockup-{k}.svg','w').write(lockup(k)); open(f'out/lockup-{k}-dark.svg','w').write(lockup(k,True))
