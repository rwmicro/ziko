import os, math
exec(open('../ziko3/gen.py').read().split('# ===== PANGOLIN')[0])
G='#A19FAE'; GD='#74717F'; W='#F8F5EF'; PATCH='#2B2832'; AMB='#FFB21E'
def tail(x,y,sc=1):
    o=[]
    pts=[(x+math.sin(t*0.5)*30*sc - t*2*sc, y - t*9*sc) for t in range(0,14)]
    for i in range(len(pts)-1):
        (x1,y1),(x2,y2)=pts[i],pts[i+1]
        o.append(f'<path d="M{x1:.1f} {y1:.1f} L{x2:.1f} {y2:.1f}" stroke="{PATCH if i%2 else W}" stroke-width="{16*sc}" stroke-linecap="round"/>')
    return ''.join(o)
def btail(p0,p1,p2,p3,sw,n=9,steps=180,edge=None):
    def B(t):
        u=1-t
        return tuple(u**3*a+3*u*u*t*b+3*u*t*t*c+t**3*d for a,b,c,d in zip(p0,p1,p2,p3))
    pts=[B(i/steps) for i in range(steps+1)]
    L=[0]
    for i in range(1,len(pts)): L.append(L[-1]+math.dist(pts[i-1],pts[i]))
    tot=L[-1]; o=[]
    if edge: o.append(f'<path d="M'+' L'.join(f'{x:.1f} {y:.1f}' for x,y in pts)+f'" fill="none" stroke="{edge}" stroke-width="{sw+5}" stroke-linecap="round"/>')
    for k in range(n):
        seg=[p for p,l in zip(pts,L) if k*tot/n<=l<=(k+1)*tot/n+1]
        d='M'+' L'.join(f'{x:.1f} {y:.1f}' for x,y in seg)
        col=W if k%2==0 else PATCH
        o.append(f'<path d="{d}" fill="none" stroke="{col}" stroke-width="{sw}" stroke-linecap="round"/>')
    return ''.join(o)
def maki(mood, body=True):
    o=[]
    if body:
        o.append(btail((120,168),(190,196),(196,110),(178,78),15))
    # ears
    for x,s in ((44,-1),(156,1)):
        o.append(f'<path d="M{x-s*-2} 66 L{x+s*14} 18 L{x+s*-26} 50 Z" fill="{GD}" stroke="{GD}" stroke-width="10" stroke-linejoin="round"/>')
        o.append(f'<path d="M{x+s*2} 58 L{x+s*12} 30 L{x+s*-14} 52 Z" fill="{W}"/>')
    # head
    o.append(f'<path d="M100 36 C152 36 176 72 172 106 C168 146 136 172 100 172 C64 172 32 146 28 106 C24 72 48 36 100 36Z" fill="{G}"/>')
    # white face mask
    o.append(f'<path d="M100 54 C140 54 156 82 152 112 C148 140 126 160 100 160 C74 160 52 140 48 112 C44 82 60 54 100 54Z" fill="{W}"/>')
    # forehead dark stripe
    o.append(f'<path d="M92 40 q8 -4 16 0 l-4 30 q-4 4 -8 0z" fill="{GD}"/>')
    # eye patches (slanted)
    for x,s in ((74,-1),(126,1)):
        o.append(f'<path d="M{x} 74 C{x+s*26} 76 {x+s*26} 114 {x+s*4} 116 C{x-s*16} 118 {x-s*20} 96 {x-s*6} 82 Z" fill="{PATCH}" transform="rotate({s*-8} {x} 96)"/>')
    # eyes
    for x,s in ((76,-1),(124,1)):
        if mood=='laugh':
            o.append(f'<path d="M{x-12} 100 Q{x} 84 {x+12} 100" stroke="{W}" stroke-width="6" fill="none" stroke-linecap="round"/>')
            continue
        r=13 if mood!='shock' else 16
        o.append(f'<circle cx="{x}" cy="96" r="{r}" fill="{AMB}"/>')
        pr=6.5 if mood!='shock' else 3
        lx = (3 if x<100 else -1) if mood=='happy' else 0
        ly = (-2 if x<100 else 3) if mood=='happy' else 0
        o.append(f'<circle cx="{x+lx}" cy="{96+ly}" r="{pr}" fill="{INK}"/><circle cx="{x+lx+3}" cy="{92+ly}" r="2.6" fill="#fff"/>')
    # brows
    if mood=='happy':
        o.append(f'<path d="M58 72 q14 -10 28 -2" stroke="{PATCH}" stroke-width="6" fill="none" stroke-linecap="round"/><path d="M114 66 q14 -6 28 4" stroke="{PATCH}" stroke-width="6" fill="none" stroke-linecap="round"/>')
    elif mood=='shock':
        o.append(f'<path d="M58 70 L86 62" stroke="{PATCH}" stroke-width="6" stroke-linecap="round"/><path d="M142 70 L114 62" stroke="{PATCH}" stroke-width="6" stroke-linecap="round"/>')
        o.append(f'<path d="M160 70 q6 10 0 16 q-6 -6 0 -16z" fill="{TEAR}"/>')
    else:
        o.append(f'<path d="M50 104 q-6 12 0 18 q6 -6 0 -18z" fill="{TEAR}"/><path d="M150 104 q6 12 0 18 q-6 -6 0 -18z" fill="{TEAR}"/>')
    # snout + nose
    o.append(f'<path d="M100 112 C116 112 120 128 112 136 L88 136 C80 128 84 112 100 112Z" fill="{W}"/>')
    o.append(f'<path d="M90 118 Q100 112 110 118 Q104 128 100 128 Q96 128 90 118Z" fill="{PATCH}"/><ellipse cx="96" cy="117" rx="3" ry="1.6" fill="#fff" opacity=".5"/>')
    o.append(gmouth(100,138,28,mood) if mood!='shock' else f'<ellipse cx="100" cy="146" rx="8" ry="10" fill="{MOUTH}"/>')
    o.append(f'<ellipse cx="58" cy="128" rx="8" ry="4.5" fill="#FF8FA3" opacity=".55"/><ellipse cx="142" cy="128" rx="8" ry="4.5" fill="#FF8FA3" opacity=".55"/>')
    if mood=='laugh': o.append(sparkle(24,40,8,AMB)+sparkle(178,150,6,AMB))
    return ''.join(o)
for m in ('happy','shock','laugh'): open(f'out/maki-{m}.svg','w').write(svg(200,200,maki(m)))
BGI='#13A39A'
icon=svg(1024,1024,f'<g transform="translate(22 60) scale(4.9)">{maki("happy",body=False)}</g>',BGI)
open('out/icon-maki.svg','w').write(icon)
def lock(dark=False):
    ink=DINK if dark else INK; bg=DPAPER if dark else PAPER
    P={}
    def o_eye(cx,s,base,w,bb):
        r=(bb[3]-bb[1])*s/2; c=cx+(bb[0]+bb[2])/2*s; cy=base-(bb[1]+bb[3])/2*s
        P.update(c=c,cy=cy,r=r)
        return (f'<circle cx="{c}" cy="{cy}" r="{r*1.05}" fill="{PATCH if not dark else "#4A4652"}"/><circle cx="{c}" cy="{cy}" r="{r*0.68}" fill="{AMB}"/>'
                f'<circle cx="{c+r*0.08}" cy="{cy}" r="{r*0.34}" fill="{INK}"/><circle cx="{c+r*0.25}" cy="{cy-r*0.2}" r="{r*0.13}" fill="#fff"/>')
    g,end=word('ziko',320,225,220,ink,repl={3:o_eye})
    # ringed tail coming off the o, curling up
    c,cy,r=P['c'],P['cy'],P['r']
    g=btail((c+r*0.7,cy+r*0.75),(c+r*2.3,cy+r*1.0),(c+r*2.4,cy-r*1.9),(c+r*1.25,cy-r*1.75),r*0.36,n=9,edge=None if dark else INK)+g
    inner=icon[icon.index('<rect'):icon.rindex('</svg>')]
    icsv=f'<svg x="30" y="30" width="240" height="240" viewBox="0 0 1024 1024"><clipPath id="c{dark}"><rect width="1024" height="1024" rx="230"/></clipPath><g clip-path="url(#c{dark})">{inner}</g></svg>'
    return svg(int(P['c']+P['r']*2.8+40),300,icsv+g,bg)
open('out/lockup-maki.svg','w').write(lock()); open('out/lockup-maki-dark.svg','w').write(lock(True))
