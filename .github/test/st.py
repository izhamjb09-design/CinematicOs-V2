# st.py file key=value …: changes text settings in a preferences file of DataStore. "\n" in a value is a line break; an empty value removes the key.
import sys
def vi(n):
    o=b''
    while True:
        b=n&127; n>>=7
        if n: o+=bytes([b|128])
        else: return o+bytes([b])
def rv(b,i):
    n=s=0
    while True:
        c=b[i]; i+=1; n|=(c&127)<<s; s+=7
        if c<128: return n,i
f=sys.argv[1]; b=open(f,'rb').read(); i=0; d={}
while i<len(b):
    t,i=rv(b,i); n,i=rv(b,i); e=b[i:i+n]; i+=n; _,j=rv(e,0); m,j=rv(e,j); k=e[j:j+m].decode(); d[k]=e
for a in sys.argv[2:]:
    k,v=a.split('=',1); v=v.replace('\\n','\n').replace('\\t','\t').encode(); d.pop(k,None)
    if v:
        x=b'\x2a'+vi(len(v))+v; kb=k.encode(); d[k]=b'\x0a'+vi(len(kb))+kb+b'\x12'+vi(len(x))+x
open(f,'wb').write(b''.join(b'\x0a'+vi(len(e))+e for e in d.values()))
