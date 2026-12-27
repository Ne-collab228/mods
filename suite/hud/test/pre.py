import os,re,sys,shutil
def ver(v): return tuple(int(x) for x in v.split('.'))+(0,)*(3-len(v.split('.')))
def atom(a,mc,l):
    a=a.strip()
    if a.startswith('!'): return not atom(a[1:],mc,l)
    if a in('fabric','neoforge','forge'): return a==l
    op,v=re.match(r'(>=|<=|>|<|=)\s*([0-9.]+)$',a).groups()
    x,y=ver(mc),ver(v)
    return {'>=':x>=y,'<=':x<=y,'>':x>y,'<':x<y,'=':x==y}[op]
def test(e,mc,l): return any(all(atom(a,mc,l) for a in o.split('&&')) for o in e.split('||'))
def choose(t,mc,l):
    out=[];st=[];on=True
    for line in t.split('\n'):
        s=line.strip()
        if not s.startswith('//?'):
            out.append(line if on else '');continue
        c=s[3:].strip();out.append('')
        if c.startswith('if '):
            r=test(c[3:],mc,l);st.append([r,r,on])
        elif c.startswith('elif '):
            b=st[-1];b[0]=not b[1] and test(c[5:],mc,l);b[1]|=b[0]
        elif c=='else': b=st[-1];b[0]=not b[1];b[1]=True
        elif c=='end': on=st.pop()[2];continue
        on=st[-1][2] and st[-1][0]
    assert not st
    return '\n'.join(out)
mc,l,out=sys.argv[1:4]
shutil.rmtree(out,ignore_errors=True)
words={'studio.hvoya.core':'studio.hvoya.hud.core','__MOD_ID__':'hvoya_hud','__MOD_NAME__':'Hvoya HUD','__MOD_MAIN__':'studio.hvoya.hud.HudMod','__CORE__':'hvoya_hud_core','__GRAPHICS__':'GuiGraphics'}
def rep(t):
    for k,v in words.items(): t=t.replace(k,v)
    return t
for root in ('/home/user/mods/suite/core/src/java','/home/user/mods/suite/hud/src/java','/home/user/mods/suite/core/src/resources','/home/user/mods/suite/hud/src/resources'):
    for d,_,fs in os.walk(root):
        for f in fs:
            p=os.path.join(d,f);r=os.path.relpath(p,root)
            r=rep(r.replace('studio/hvoya/core','studio/hvoya/hud/core'))
            q=os.path.join(out,r);os.makedirs(os.path.dirname(q),exist_ok=True)
            if not re.search(r'\.(java|json|toml|mcmeta)$',f): shutil.copy(p,q);continue
            t=rep(choose(open(p,encoding='utf-8').read(),mc,l))
            if f.endswith('.java') and not t.strip(): continue
            open(q,'w',encoding='utf-8').write(t)
