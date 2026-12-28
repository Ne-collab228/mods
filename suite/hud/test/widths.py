import zipfile,json,io,sys,os
from PIL import Image
jar=sys.argv[1]; z=zipfile.ZipFile(jar)
W={' ':4}
def load(name):
    d=json.load(z.open('assets/minecraft/font/'+name+'.json'))
    for p in d['providers']:
        if p['type']=='reference': load(p['id'].split(':')[1])
        elif p['type']=='bitmap':
            f=p['file'].split(':')[1]
            im=Image.open(io.BytesIO(z.read('assets/minecraft/textures/'+f))).convert('RGBA')
            rows=p['chars'];cw=im.width//len(rows[0]);ch=im.height//len(rows);h=p.get('height',8)
            a=im.split()[3]
            for j,row in enumerate(rows):
                for i,c in enumerate(row):
                    if c=='\0' or c in W: continue
                    box=a.crop((i*cw,j*ch,(i+1)*cw,(j+1)*ch)).getbbox()
                    w=box[2] if box else 0
                    W[c]=int(0.5+w*h/ch)+1
load('default')
def width(s): return sum(W[c] for c in s)  # KeyError, если знака нет в шрифте
d=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../src/resources/assets/hvoya_hud/lang/')
LIMIT=152-4; bad=0
for lang,on,off in (('ru_ru','Вкл.','Выкл.'),('en_us','ON','OFF')):
    mc=None
    L=json.load(open(d+lang+'.json'))
    labels=[]
    for k in ('visible','other_dimension','dawn_always','warning','background','shadow'):
        labels+= [L['option.hvoya_hud.'+k]+': '+v for v in (on,off)]
    for k,w in L.items():
        if not k.startswith('widget.'): continue
        labels+=[w+': '+v for v in (on,off)]
        labels+=[w+': '+L[a] for a in L if a.startswith('anchor.')]
    labels+=[L['option.hvoya_hud.threshold']+': 50%',L['option.hvoya_hud.scale']+': 200%']
    labels+=[L[k] for k in ('screen.hvoya_hud.editor','screen.hvoya_hud.reset_harvest','screen.hvoya_hud.reset_all') if k in L]
    m=sorted(((width(s),s) for s in labels),reverse=True)
    over=[x for x in m if x[0]>LIMIT]; bad+=len(over)
    print(lang,'labels',len(m),'max',m[:3],'over',len(over),over[:12])
sys.exit(1 if bad else 0)
