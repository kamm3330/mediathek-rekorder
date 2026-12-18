# Erzeugt Icon und TV-Banner (python3 mkicon.py)
from PIL import Image, ImageDraw, ImageFont
F="/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
AMBER=(255,179,0,255); WHITE=(245,248,250,255); DARK=(12,24,38,255)
def motiv(n):
    """Filmklappe mit Abspielpfeil, darunter Pfeil in die Netzwerk-Ablage; n = Kantenlänge"""
    k=n*4; im=Image.new("RGBA",(k,k),(0,0,0,0)); d=ImageDraw.Draw(im); s=k/100
    R=lambda x0,y0,x1,y1,r,f: d.rounded_rectangle([x0*s,y0*s,x1*s,y1*s],r*s,fill=f)
    P=lambda pts,f: d.polygon([(x*s,y*s) for x,y in pts],fill=f)
    # Bildschirm / Klappe
    R(10,16,90,64,6,WHITE); R(10,6,90,20,4,DARK)
    for x in range(12,90,16): P([(x,6),(x+8,6),(x+3,20),(x-5 if x>14 else 10,20)],WHITE)
    R(15,24,85,59,3,DARK)
    P([(42,30),(42,53),(62,41.5)],AMBER)
    # Pfeil nach unten
    R(45.5,62,54.5,74,1,AMBER); P([(36,72),(64,72),(50,85)],AMBER)
    # Ablage
    R(12,80,24,97,3,WHITE); R(76,80,88,97,3,WHITE); R(12,88,88,97,3,WHITE)
    d.ellipse([76*s,90.5*s,80.5*s,95*s],fill=(46,160,67,255))
    return im.resize((n,n),Image.LANCZOS)
def grad(w,h):
    im=Image.new("RGBA",(w,h)); p=im.load(); a=(30,111,168); b=(11,30,51)
    for y in range(h):
        for x in range(w):
            t=(x/w+y/h)/2; p[x,y]=tuple(int(a[i]+(b[i]-a[i])*t) for i in range(3))+(255,)
    return im
# Adaptives Icon: 108dp, sichtbarer Bereich 66dp
for dpi,n in(("xxhdpi",324),("xxxhdpi",432)):
    im=Image.new("RGBA",(n,n),(0,0,0,0)); m=int(n*0.52); im.alpha_composite(motiv(m),((n-m)//2,(n-m)//2))
    im.save(f"res/mipmap-{dpi}/ic_fore.png")
b=grad(640,360); b.alpha_composite(motiv(230),(34,65)); d=ImageDraw.Draw(b)
d.text((296,112),"Mediathek",font=ImageFont.truetype(F,54),fill=WHITE)
d.text((296,178),"Rekorder",font=ImageFont.truetype(F,54),fill=AMBER)
d.text((299,252),"direkt aufs Netzlaufwerk",font=ImageFont.truetype(F.replace("-Bold",""),25),fill=(190,215,235,255))
b.convert("RGB").save("res/drawable-xhdpi/banner.png")
v=grad(512,512); v.alpha_composite(motiv(360),(76,76)); mask=Image.new("L",(512,512),0); ImageDraw.Draw(mask).rounded_rectangle([0,0,511,511],100,fill=255); v.putalpha(mask); v.save("icon-512.png")
motiv(128).save("res/drawable-xhdpi/logo.png")
