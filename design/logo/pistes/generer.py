from fontTools.ttLib import TTFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.boundsPen import BoundsPen
import os
F=TTFont('/mnt/project-files/design-system/polices/allo_round_black.ttf'); GS=F.getGlyphSet(); CM=F.getBestCmap()
PRI='#DD3F1A'; EDGE='#A82C0E'; SUN='#F6B93B'; APR='#F59B4B'; INK='#2A1F1A'; PAPER='#FFF9EC'; DPAPER='#17120F'; DINK='#F6EEE2'; DPRI='#F2542D'
GREEN='#9EB84A'; GDK='#6F8A2C'
def glyph(ch):
    g=GS[CM[ord(ch)]]; p=SVGPathPen(GS); g.draw(p); b=BoundsPen(GS); g.draw(b); return p.getCommands(), g.width, b.bounds
def word(text, x, base, size, fill, track=-0.02, skip=None, extra=None):
    """returns svg group, advance end. glyph coords scaled; skip: index to replace via callback extra(i,x,s)"""
    s=size/2048; out=[]; cx=x
    for i,ch in enumerate(text):
        d,w,bb=glyph(ch)
        if skip is not None and i in skip:
            out.append(extra(i,cx,s,base,w,bb))
        else:
            out.append(f'<path d="{d}" transform="translate({cx:.2f} {base:.2f}) scale({s:.5f} {-s:.5f})" fill="{fill}"/>')
        cx+=w*s+track*size
    return ''.join(out), cx
def svg(w,h,body,bg=None):
    b=f'<rect width="{w}" height="{h}" fill="{bg}"/>' if bg else ''
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}">{b}{body}</svg>\n'
def head(tx,ty,sc,eyes=True,smile=True,color=GREEN):
    # Lézo head from the mascot (viewBox 120), bbox x14-106 y20-74
    e=''
    if eyes: e=(f'<circle cx="27" cy="44" r="9.5" fill="#fff"/><circle cx="93" cy="44" r="9.5" fill="#fff"/>'
           f'<circle cx="29" cy="45" r="6.5" fill="{INK}"/><circle cx="91" cy="45" r="6.5" fill="{INK}"/>'
           f'<circle cx="31" cy="42.5" r="2.2" fill="#fff"/><circle cx="93" cy="42.5" r="2.2" fill="#fff"/>')
    m=f'<path d="M44 58q16 10 32 0" stroke="{INK}" stroke-width="3.4" fill="none" stroke-linecap="round"/>' if smile else ''
    return (f'<g transform="translate({tx} {ty}) scale({sc})"><g fill="{color}"><path d="M18 48q2-26 42-28q40 2 42 28q-2 24-42 26q-40-2-42-26z"/>'
            f'<circle cx="27" cy="44" r="13"/><circle cx="93" cy="44" r="13"/></g>'
            f'<g fill="{GDK}"><circle cx="60" cy="30" r="3"/><circle cx="50" cy="34" r="2"/><circle cx="70" cy="34" r="2"/></g>'
            f'<ellipse cx="34" cy="62" rx="6" ry="3.6" fill="#FF8F7A" opacity=".45"/><ellipse cx="86" cy="62" rx="6" ry="3.6" fill="#FF8F7A" opacity=".45"/>'
            f'{e}{m}</g>')
def bubble(x,y,w,h,r,fill,tail='bl',extra='',shadow=None):
    if tail=='bl':
        a=(x+w*0.16,y+h-r*0.5); tip=(x+w*0.05,y+h+h*0.2); b=(x+w*0.44,y+h-1)
        t=f'M{a[0]} {a[1]} Q{x+w*0.17} {y+h+h*0.1} {tip[0]} {tip[1]} Q{x+w*0.3} {y+h+h*0.12} {b[0]} {b[1]}Z'
    else:
        a=(x+w*0.84,y+h-r*0.5); tip=(x+w*0.95,y+h+h*0.2); b=(x+w*0.56,y+h-1)
        t=f'M{a[0]} {a[1]} Q{x+w*0.83} {y+h+h*0.1} {tip[0]} {tip[1]} Q{x+w*0.7} {y+h+h*0.12} {b[0]} {b[1]}Z'
    shape=f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}"/><path d="{t}" stroke-linejoin="round" stroke-width="{r*0.12}"/>'
    sh=f'<g fill="{shadow}" stroke="{shadow}" transform="translate(0 {h*0.05:.0f})">{shape}</g>' if shadow else ''
    return f'{sh}<g fill="{fill}" stroke="{fill}" {extra}>{shape}</g>'

S=1024
icons={}
# A — Lézo sur tuile orange, dans une bulle
icons['A']=(f'<rect width="{S}" height="{S}" fill="{PRI}"/>'
   + bubble(150,180,724,560,230,'#FFF9EC',shadow=EDGE) + head(512-60*5.2,470-47*5.2,5.2))
# B — deux bulles qui se répondent
icons['B']=(f'<rect width="{S}" height="{S}" fill="{PAPER}"/>'
   + bubble(384,400,520,420,190,SUN,'br',shadow='#C98A12') + bubble(120,150,520,420,190,PRI,'bl',shadow=EDGE)
   + f'<g fill="#fff"><circle cx="290" cy="360" r="36"/><circle cx="380" cy="360" r="36"/><circle cx="470" cy="360" r="36"/></g>'
   + f'<path d="M580 660 q84 60 168 0" stroke="{INK}" stroke-width="34" fill="none" stroke-linecap="round"/>')
# C — monogramme k dans une bulle
d,w,bb=glyph('k'); s=600/2048; gw=(bb[2]-bb[0])*s; gh=(bb[3]-bb[1])*s
kx=512-gw/2-bb[0]*s; kb=512+gh/2-30
icons['C']=(f'<rect width="{S}" height="{S}" fill="{PRI}"/>' + bubble(170,160,684,620,250,'#FFF9EC',shadow=EDGE)
   + f'<path d="{d}" transform="translate({kx:.1f} {kb+bb[1]*s:.1f}) scale({s:.4f} {-s:.4f})" fill="{PRI}"/>')
# D — le « o » bulle avec les yeux de Lézo
def obubble(cx,cy,r,col,ring,eyes=True,ink=INK,shadow=None,er=0.2):
    def shape(dy=0):
        t=(f'<path d="M{cx-r*0.78} {cy+r*0.45+dy} Q{cx-r*0.8} {cy+r*0.85+dy} {cx-r*1.02} {cy+r*1.08+dy} '
           f'Q{cx-r*0.55} {cy+r*1.1+dy} {cx-r*0.22} {cy+r*0.9+dy}Z" fill="{col if dy==0 else shadow}"/>')
        return t+f'<circle cx="{cx}" cy="{cy+dy}" r="{r}" fill="{col if dy==0 else shadow}"/>'
    out=(shape(r*0.1) if shadow else '')+shape()
    if eyes:
        out+=(f'<circle cx="{cx-r*0.3}" cy="{cy-r*0.02}" r="{r*er}" fill="{ink}"/><circle cx="{cx+r*0.3}" cy="{cy-r*0.02}" r="{r*er}" fill="{ink}"/>'
            f'<circle cx="{cx-r*0.24}" cy="{cy-r*0.09}" r="{r*er*0.36}" fill="#fff"/><circle cx="{cx+r*0.36}" cy="{cy-r*0.09}" r="{r*er*0.36}" fill="#fff"/>')
    return out
icons['D']=(f'<rect width="{S}" height="{S}" fill="{PRI}"/>' + obubble(540,470,310,'#FFF9EC',0,shadow=EDGE))
os.makedirs('out',exist_ok=True)
for k,b in icons.items(): open(f'out/icon-{k}.svg','w').write(svg(S,S,b))
# wordmarks
def lockup(k,dark=False):
    ink=DINK if dark else INK; bg=DPAPER if dark else PAPER; pri=DPRI if dark else PRI
    H=300; size=220; base=225
    ic=f'<svg x="30" y="30" width="240" height="240" viewBox="0 0 {S} {S}"><clipPath id="c{k}{dark}"><rect width="{S}" height="{S}" rx="230"/></clipPath><g clip-path="url(#c{k}{dark})">{icons[k]}</g></svg>'
    if k=='D':
        def ex(i,cx,s,base,w,bb):
            r=(bb[3]-bb[1])*s/2; c=cx+(bb[0]+bb[2])/2*s; cy=base-(bb[1]+bb[3])/2*s
            return obubble(c,cy,r*1.02,pri,0.5,ink=ink) .replace('fill="#fff"/>','fill="%s"/>'%bg,1) if False else obubble(c,cy,r*1.02,pri,0,ink='#fff',er=0.19)
        g,end=word('kiko',320,base,size,ink,skip=[3],extra=ex)
    else:
        g,end=word('kiko',320,base,size,ink)
    W=int(end+40)
    return svg(W,H,ic+g,bg)
for k in icons:
    open(f'out/lockup-{k}.svg','w').write(lockup(k)); open(f'out/lockup-{k}-dark.svg','w').write(lockup(k,True))
