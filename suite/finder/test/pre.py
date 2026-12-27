import sys,os,re,glob
src,out,mc,loader=sys.argv[1:5]
def cmp(a,b):
    x=[int(i) for i in a.split('.')];y=[int(i) for i in b.split('.')];n=max(len(x),len(y));x+=[0]*(n-len(x));y+=[0]*(n-len(y));return (x>y)-(x<y)
def atom(a):
    if a.startswith('!'): return not atom(a[1:].strip())
    if a in('fabric','neoforge','forge'): return a==loader
    op,v=re.match(r'(>=|<=|>|<|=)\s*([0-9.]+)',a).groups();c=cmp(mc,v)
    return {'>=':c>=0,'<=':c<=0,'>':c>0,'<':c<0,'=':c==0}[op]
def test(e): return any(all(atom(a.strip()) for a in p.split('&&')) for p in e.split('||'))
for f in glob.glob(src+'/**/*.java',recursive=True):
    st=[];on=True;res=[]
    for l in open(f):
        t=l.strip()
        if not t.startswith('//?'):
            res.append(l if on else '\n');continue
        c=t[3:].strip()
        if c.startswith('if '): r=test(c[3:]);st.append([r,r,on])
        elif c.startswith('elif '): b=st[-1];b[0]=not b[1] and test(c[5:]);b[1]|=b[0]
        elif c=='else': b=st[-1];b[0]=not b[1];b[1]=True
        elif c=='end': on=st.pop()[2];res.append('\n');continue
        on=st[-1][2] and st[-1][0];res.append('\n')
    assert not st,f
    p=os.path.join(out,os.path.relpath(f,src));os.makedirs(os.path.dirname(p),exist_ok=True);open(p,'w').write(''.join(res))
