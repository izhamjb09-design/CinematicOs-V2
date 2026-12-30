"""Makes every interface sound of CinematicOS from nothing but sums of waves and noise. No recording and no sound of any other maker is used."""
import numpy as np, os, subprocess, sys
from scipy.signal import butter, sosfilt, fftconvolve
R=48000; rng=np.random.default_rng(7)
def t(d): return np.arange(int(R*d))/R
def env(n,a,tau): x=np.arange(n)/R; return np.minimum(1,x/max(a,1e-4))*np.exp(-np.maximum(0,x-a)/tau)
def note(f,d,parts,tau,a=.002,to=None,bend=.06):
    x=t(d); ff=f if to is None else to+(f-to)*np.exp(-x/bend); ph=2*np.pi*np.cumsum(np.broadcast_to(ff,x.shape))/R
    return sum(g*np.sin(ph*m)*env(len(x),a,tau*k) for m,g,k in parts)
def noise(d,lo,hi,a,tau): return sosfilt(butter(2,[lo,min(hi,R*.48)],'band',fs=R,output='sos'),rng.standard_normal(int(R*d)))*env(int(R*d),a,tau)*2
def whoosh(d,f0,f1,peak=.45,w=.7):
    """A breath of air whose pitch moves from f0 to f1."""
    n=int(R*d); x=np.linspace(0,1,n); src=rng.standard_normal(n); out=np.zeros(n); k=10
    for i in range(k): c=f0*(f1/f0)**((i+.5)/k); b=sosfilt(butter(2,[c*(1-w*.45),min(c*(1+w*.6),R*.45)],'band',fs=R,output='sos'),src); out+=b*np.exp(-((x-(i+.5)/k)/(1/k))**2)
    return out*np.where(x<peak,np.sin(x/peak*np.pi/2)**2,np.cos((x-peak)/(1-peak)*np.pi/2)**2)
def mix(*ps):
    n=max(int(s*R)+len(x) for s,x in ps); o=np.zeros(n)
    for s,x in ps: i=int(s*R); o[i:i+len(x)]+=x
    return o
def room(x,size,wet,dark=6000):
    n=int(R*size); ir=rng.standard_normal(n)*np.exp(-np.arange(n)/(R*size/5)); ir=sosfilt(butter(1,dark,'low',fs=R,output='sos'),ir); ir/=np.sqrt((ir**2).sum()); w=fftconvolve(x,ir); w[:len(x)]*=1; return np.pad(x,(0,len(w)-len(x)))*(1-wet*.4)+w*wet
def st(f,n): return f*2**(n/12)
# ---- One UI: round, soft, a little wood in it. G major ----
SOFT=[(1,1,1),(2,.22,.55),(3,.06,.35)]; G=392.
def u(f,d=.22,tau=.05,**k): return note(f,d,SOFT,tau,a=.004,**k)
def oneui():
    S={}; tap=mix((0,note(1150,.05,[(1,1,1),(2,.15,.5)],.009,a=.0015,to=820,bend=.008)),(0,noise(.03,1500,5000,.001,.004)*.08)); S['touch']=tap
    S['select']=mix((0,u(st(G,7),.16,.035)),(.0,tap*.5)); S['app_open']=mix((0,whoosh(.26,500,1900)*.35),(.02,u(st(G,0),.3,.07)),(.085,u(st(G,7),.34,.09)*.9)); S['app_close']=mix((0,whoosh(.24,1700,450)*.32),(.01,u(st(G,7),.28,.06)*.8),(.075,u(st(G,0),.3,.07)*.8))
    S['folder_open']=mix((0,u(st(G,4),.2,.05)),(.055,u(st(G,9),.26,.07)*.85)); S['folder_close']=mix((0,u(st(G,9),.18,.045)*.85),(.055,u(st(G,4),.22,.055)*.8))
    S['page']=mix((0,whoosh(.15,700,1300)*.4),(.02,u(st(G,2),.12,.022)*.35)); S['dock']=mix((0,tap),(.0,u(st(G,4),.12,.028)*.55))
    S['drawer_open']=mix((0,whoosh(.3,450,2100)*.42),(.06,u(st(G,7),.26,.06)*.6)); S['drawer_close']=mix((0,whoosh(.26,1900,420)*.4),(.05,u(st(G,2),.22,.05)*.5))
    S['recent_open']=mix((0,whoosh(.28,600,1500)*.35),*[(.03+.045*i,u(st(G,[0,4,7][i]),.22,.05)*.6) for i in range(3)]); S['recent_close']=mix((0,whoosh(.24,1400,600)*.35),(.03,u(st(G,4),.2,.045)*.55),(.075,u(st(G,0),.2,.045)*.5))
    S['control_open']=mix((0,whoosh(.24,800,1900)*.32),(.03,u(st(G,5),.26,.06)*.8),(.08,u(st(G,12),.28,.07)*.55)); S['control_close']=mix((0,whoosh(.2,1700,800)*.3),(.02,u(st(G,5),.22,.045)*.7))
    S['notes_open']=mix((0,whoosh(.24,700,1500)*.32),(.03,u(st(G,2),.24,.055)*.8),(.08,u(st(G,9),.26,.065)*.55)); S['notes_close']=mix((0,whoosh(.2,1400,700)*.3),(.02,u(st(G,2),.2,.045)*.7))
    S['dismiss']=mix((0,whoosh(.17,900,2600,.3)*.5),(.01,u(st(G,9),.12,.025,to=st(G,14),bend=.05)*.45)); S['nav']=mix((0,tap*.8),(.004,u(st(G,-3),.12,.025)*.55))
    S['on']=mix((0,u(st(G,4),.14,.03)),(.05,u(st(G,11),.22,.05)*.85)); S['off']=mix((0,u(st(G,11),.13,.028)*.8),(.05,u(st(G,4),.2,.042)*.8)); S['slide']=u(st(G,12),.1,.016)*.8
    S['dialog_open']=mix((0,u(G,.24,.06)),(.0,u(st(G,7),.24,.05)*.5)); S['dialog_close']=mix((0,u(st(G,-2),.2,.045)),(0,u(st(G,5),.18,.035)*.4))
    S['success']=mix(*[(.085*i,u(st(G,[0,4,7,12][i]),.42,.11)*[.75,.75,.8,.9][i]) for i in range(4)]); S['error']=mix((0,u(st(G,-1),.2,.05)),(.13,u(st(G,-4),.32,.08)))
    S['theme']=mix((0,whoosh(.6,350,2600)*.32),*[(.05+.08*i,u(st(G,[0,7,12,16][i]),.5,.14)*.65) for i in range(4)]); S['wallpaper']=mix((0,whoosh(.45,500,1700)*.38),(.1,u(st(G,4),.5,.13)*.6),(.18,u(st(G,11),.55,.15)*.55))
    S['place']=mix((0,u(st(G,-5),.16,.032,to=st(G,-8),bend=.03)),(0,tap*.6)); S['pin']=mix((0,tap*.7),(.03,u(st(G,7),.18,.04)*.8),(.09,u(st(G,12),.24,.06)*.75))
    S['notify']=mix((0,u(st(G,7),.5,.14)),(.13,u(st(G,14),.7,.2)*.85)); return {k:room(v,.18,.16,5000) for k,v in S.items()}
# ---- Nothing: dry, straight, measured. Pitches are plain multiples of 440 ----
def sq(f,d,duty=.5,a=.0008,rel=.004):
    x=t(d); k=np.arange(1,int(min(9000,R*.4)//f)+1); w=sum(np.sin(2*np.pi*f*n*x)*(np.sin(np.pi*n*duty)*2/(np.pi*n)) for n in k); e=np.minimum(1,x/a)*np.minimum(1,(d-x)/rel); return w*e*.8
def relay(p=1.): return mix((0,noise(.02,2200*p,7200*p,.0003,.0022)),(0,note(310*p,.03,[(1,1,1)],.005,a=.0005)*.7))
def nothing():
    S={}; k=relay(); b=440.; S['touch']=k*.9; S['select']=mix((0,k*.6),(.012,sq(b*3,.03)*.5)); S['app_open']=mix((0,k*.6),(.02,sq(b*2,.035)*.55),(.075,sq(b*3,.055)*.55)); S['app_close']=mix((0,sq(b*3,.035)*.5),(.055,sq(b*2,.045)*.5),(.115,relay(.8)*.55))
    S['folder_open']=mix((0,relay(1.2)*.7),(.05,relay(1.5)*.6),(.055,sq(b*4,.02)*.35)); S['folder_close']=mix((0,relay(1.5)*.6),(.05,relay(1.)*.7)); S['page']=mix((0,relay(.7)*.55),(.028,relay(.9)*.4)); S['dock']=mix((0,relay(.85)*.9),(.004,sq(b*1.5,.022)*.35))
    S['drawer_open']=mix(*[(.028*i,sq(b*(2+i*.5),.018)*.42) for i in range(5)]); S['drawer_close']=mix(*[(.028*i,sq(b*(4-i*.5),.018)*.4) for i in range(5)])
    S['recent_open']=mix(*[(.05*i,relay(.8+.2*i)*.7) for i in range(3)],(.15,sq(b*3,.03)*.4)); S['recent_close']=mix(*[(.045*i,relay(1.2-.2*i)*.65) for i in range(3)])
    S['control_open']=mix((0,k*.6),(.02,sq(b*2,.024)*.5),(.06,sq(b*2,.024)*.5),(.1,sq(b*4,.03)*.42)); S['control_close']=mix((0,sq(b*4,.022)*.4),(.045,sq(b*2,.03)*.5)); S['notes_open']=mix((0,k*.6),(.02,sq(b*2.5,.05)*.5),(.085,sq(b*2.5,.02)*.4)); S['notes_close']=mix((0,sq(b*2.5,.02)*.4),(.04,k*.6))
    S['dismiss']=mix(*[(.016*i,sq(b*(3+i),.012)*.4*(1-i*.15)) for i in range(5)]); S['nav']=mix((0,relay(1.1)*.75),(.006,sq(b*2,.014)*.3)); S['on']=mix((0,k*.8),(.03,sq(b*3,.045)*.5)); S['off']=mix((0,k*.8),(.03,sq(b*1.5,.045)*.5)); S['slide']=relay(1.35)*.6
    S['dialog_open']=mix((0,sq(b*2,.045)*.5),(0,sq(b*3,.045)*.3)); S['dialog_close']=mix((0,sq(b*1.5,.04)*.5),(.045,relay(.8)*.5)); S['success']=mix((0,sq(b*2,.04)*.5),(.07,sq(b*2,.04)*.5),(.14,sq(b*4,.11)*.45)); S['error']=mix((0,sq(b*.75,.07)*.7),(.11,sq(b*.75,.11)*.7))
    S['theme']=mix(*[(.055*i,sq(b*[1,2,3,2,4,6][i],.032)*.45) for i in range(6)],(.33,k*.7)); S['wallpaper']=mix(*[(.03*i,noise(.02,900*(1+i*.35),3000*(1+i*.35),.001,.005)*.5) for i in range(8)],(.25,sq(b*3,.05)*.4)); S['place']=mix((0,relay(.6)),(.03,relay(.6)*.5)); S['pin']=mix((0,relay(.9)*.8),(.05,sq(b*3,.024)*.45),(.09,sq(b*4,.04)*.42))
    S['notify']=mix((0,sq(b*2,.05)*.55),(.08,sq(b*2,.05)*.55),(.16,sq(b*3,.05)*.5),(.3,sq(b*2,.1)*.5)); return {k:room(v,.05,.07,7000) for k,v in S.items()}
# ---- iOS: thin glass and air. E major, high and light ----
def gl(f,d=.3,tau=.07,a=.001): return note(f,d,[(1,1,1),(2.76,.32,.42),(5.4,.12,.2),(8.93,.05,.1)],tau,a=a)
def ios():
    S={}; E=659.26; tap=mix((0,gl(2100,.07,.011)*.7),(0,noise(.02,3500,11000,.0004,.0025)*.25)); S['touch']=tap; S['select']=mix((0,gl(st(E,7),.16,.03)*.8),(0,tap*.4)); air=lambda d,a,b,g: whoosh(d,a,b,.4,.9)*g
    S['app_open']=mix((0,air(.3,1200,5200,.3)),(.03,gl(st(E,4),.4,.09)*.6),(.09,gl(st(E,11),.45,.1)*.45)); S['app_close']=mix((0,air(.26,4800,1100,.28)),(.02,gl(st(E,7),.34,.07)*.5),(.08,gl(E,.36,.08)*.5))
    S['folder_open']=mix((0,gl(st(E,5),.26,.055)*.7),(.045,gl(st(E,12),.32,.075)*.5)); S['folder_close']=mix((0,gl(st(E,12),.2,.04)*.45),(.045,gl(st(E,5),.26,.055)*.6)); S['page']=mix((0,air(.14,1800,3600,.36)),(.02,gl(st(E,12),.08,.013)*.2)); S['dock']=mix((0,tap*.8),(.002,gl(st(E,3),.14,.028)*.5))
    S['drawer_open']=mix((0,air(.34,900,6000,.38)),(.08,gl(st(E,9),.32,.07)*.35)); S['drawer_close']=mix((0,air(.28,5200,900,.34)),(.05,gl(st(E,4),.26,.05)*.32)); S['recent_open']=mix((0,air(.28,1100,3800,.3)),*[(.035+.04*i,gl(st(E,[4,7,11][i]),.28,.055)*.4) for i in range(3)]); S['recent_close']=mix((0,air(.24,3600,1100,.3)),(.03,gl(st(E,7),.24,.045)*.4),(.07,gl(st(E,4),.24,.045)*.38))
    S['control_open']=mix((0,air(.24,1500,4600,.3)),(.02,gl(st(E,9),.34,.08)*.55),(.02,gl(st(E,16),.3,.05)*.25)); S['control_close']=mix((0,air(.2,4200,1500,.28)),(.01,gl(st(E,9),.24,.045)*.45)); S['notes_open']=mix((0,air(.24,1300,3800,.3)),(.02,gl(st(E,2),.34,.08)*.55),(.02,gl(st(E,9),.3,.05)*.3)); S['notes_close']=mix((0,air(.2,3500,1300,.28)),(.01,gl(st(E,2),.24,.045)*.45))
    S['dismiss']=mix((0,air(.2,2200,7000,.5)),(.0,gl(st(E,14),.12,.02)*.3)); S['nav']=mix((0,tap*.7),(.005,gl(st(E,-2),.14,.026)*.4)); S['on']=mix((0,tap*.5),(.012,gl(st(E,11),.26,.05)*.65)); S['off']=mix((0,tap*.5),(.012,gl(st(E,2),.24,.042)*.65)); S['slide']=gl(st(E,16),.07,.01)*.55
    S['dialog_open']=mix((0,gl(st(E,-3),.34,.08,.004)*.6),(.0,gl(st(E,4),.34,.07,.004)*.45)); S['dialog_close']=gl(st(E,-3),.24,.045)*.6; S['success']=mix((0,gl(st(E,0),.5,.12)*.55),(.09,gl(st(E,7),.55,.14)*.55),(.18,gl(st(E,16),.8,.2)*.42)); S['error']=mix((0,gl(st(E,-4),.22,.045)*.7),(.12,gl(st(E,-5),.4,.09)*.7))
    S['theme']=mix((0,air(.7,700,7500,.3)),*[(.06+.07*i,gl(st(E,[0,4,7,11,16][i]),.7,.17)*.38) for i in range(5)]); S['wallpaper']=mix((0,air(.5,900,4200,.36)),(.1,gl(st(E,7),.6,.15)*.4),(.17,gl(st(E,14),.6,.14)*.28)); S['place']=mix((0,gl(st(E,-7),.18,.032)*.7),(0,tap*.5)); S['pin']=mix((0,tap*.6),(.03,gl(st(E,7),.24,.05)*.5),(.08,gl(st(E,12),.34,.08)*.45))
    S['notify']=mix((0,gl(st(E,7),.7,.17)*.6),(.11,gl(st(E,4),.7,.17)*.5),(.22,gl(st(E,12),1.,.26)*.5)); return {k:room(v,.32,.22,9000) for k,v in S.items()}
# ---- CinematicOS: a low accent below, a wide room behind. D minor with an open ninth. The low part has upper partials, so that small speakers carry it ----
def bass(f=110,d=.4,tau=.09): return np.tanh(note(f*1.6,d,[(1,1,1),(2,.45,.7),(3,.22,.5)],tau,a=.003,to=f,bend=.035)*1.3)*.8
def warm(f,d=.5,tau=.13,a=.008): return sum(note(f*c,d,[(1,1,1),(2,.35,.7),(3,.16,.5),(4,.07,.4)],tau,a=a) for c in (.998,1.003))*.5
def cine():
    S={}; D=293.66; tap=mix((0,note(620,.07,[(1,1,1),(2,.3,.5)],.012,a=.001,to=400,bend=.01)),(0,noise(.03,1200,6000,.0006,.004)*.12)); S['touch']=tap; S['select']=mix((0,tap*.6),(0,warm(st(D,7),.22,.05,.003)*.7)); air=lambda d,a,b,g: whoosh(d,a,b,.5,.8)*g
    S['app_open']=mix((0,air(.42,250,2400,.42)),(.04,bass(98,.42,.1)*.75),(.07,warm(st(D,7),.5,.13)*.45),(.14,warm(st(D,14),.5,.13)*.35)); S['app_close']=mix((0,air(.34,2100,250,.38)),(.02,warm(st(D,7),.36,.08)*.4),(.09,bass(87,.36,.08)*.65))
    S['folder_open']=mix((0,warm(D,.3,.07,.003)*.6),(.06,warm(st(D,7),.36,.09)*.5)); S['folder_close']=mix((0,warm(st(D,7),.26,.05,.003)*.5),(.06,warm(D,.32,.07)*.55)); S['page']=mix((0,air(.2,400,1300,.5)),(.03,bass(120,.14,.025)*.25)); S['dock']=mix((0,tap),(0,bass(130,.16,.03)*.45))
    S['drawer_open']=mix((0,air(.42,300,3000,.48)),(.1,warm(st(D,7),.4,.1)*.35)); S['drawer_close']=mix((0,air(.34,2600,300,.44)),(.12,bass(98,.26,.05)*.45)); S['recent_open']=mix((0,air(.36,350,1900,.4)),(.02,bass(110,.3,.06)*.5),*[(.05+.06*i,warm(st(D,[0,7,14][i]),.36,.08,.004)*.36) for i in range(3)]); S['recent_close']=mix((0,air(.3,1800,350,.4)),(.03,warm(st(D,7),.3,.06,.004)*.4),(.1,bass(98,.26,.05)*.45))
    S['control_open']=mix((0,air(.3,500,2200,.38)),(.02,bass(123,.28,.06)*.4),(.04,warm(st(D,10),.4,.1)*.5)); S['control_close']=mix((0,air(.26,2000,500,.36)),(.03,warm(st(D,3),.3,.06)*.45)); S['notes_open']=mix((0,air(.3,450,1700,.38)),(.02,bass(110,.28,.06)*.4),(.04,warm(st(D,5),.4,.1)*.5)); S['notes_close']=mix((0,air(.26,1600,450,.36)),(.03,warm(st(D,-2),.3,.06)*.45))
    S['dismiss']=mix((0,air(.24,600,3600,.55)),(0,warm(st(D,12),.12,.022,.002)*.25)); S['nav']=mix((0,tap*.8),(.004,warm(st(D,-5),.18,.035,.003)*.45)); S['on']=mix((0,tap*.6),(.02,warm(st(D,9),.32,.07,.003)*.65)); S['off']=mix((0,tap*.6),(.02,warm(st(D,-3),.3,.06,.003)*.65)); S['slide']=note(st(D,12),.08,[(1,1,1),(2,.3,.5)],.012)*.6
    S['dialog_open']=mix((0,bass(110,.3,.06)*.45),(.01,warm(st(D,3),.4,.1)*.5),(.01,warm(st(D,10),.4,.09)*.35)); S['dialog_close']=mix((0,warm(st(D,3),.28,.05)*.5),(.03,bass(98,.2,.04)*.35)); S['success']=mix((0,bass(73.4*1.5,.5,.12)*.5),*[(.09*i,warm(st(D,[0,7,14,19][i]),.8,.22)*.42) for i in range(4)]); S['error']=mix((0,bass(147,.24,.05)*.6),(0,warm(st(D,1),.24,.05,.003)*.6),(.15,bass(131,.34,.07)*.6),(.15,warm(st(D,-2),.36,.08,.003)*.6))
    S['theme']=mix((0,air(1.,200,4200,.42)),(.38,bass(73.4,.8,.2)*.8),*[(.4+.05*i,warm(st(D,[0,7,14,17][i]),1.2,.36)*.38) for i in range(4)]); S['wallpaper']=mix((0,air(.7,250,1800,.46)),(.2,bass(87,.5,.12)*.5),(.24,warm(st(D,5),.8,.22)*.4),(.3,warm(st(D,12),.8,.22)*.3)); S['place']=mix((0,bass(105,.22,.04)*.85),(0,tap*.5)); S['pin']=mix((0,tap*.7),(.03,warm(st(D,7),.3,.07,.003)*.5),(.1,warm(st(D,14),.42,.1)*.42))
    S['notify']=mix((0,bass(110,.4,.09)*.4),(.0,warm(st(D,7),.8,.2)*.55),(.16,warm(st(D,14),1.1,.3)*.5)); return {k:room(v,.55,.26,4500) for k,v in S.items()}
# How strong each kind may be; a touch is heard hundreds of times a day
LOUD={'touch':-31,'dock':-30,'slide':-33,'page':-33,'nav':-31,'select':-29,'success':-24,'theme':-24,'notify':-23,'error':-25,'wallpaper':-26}
MOST={'touch':.12,'dock':.16,'slide':.1,'page':.24,'nav':.18,'select':.24}
def level(x,db):
    """Evens out by the loudest 50 ms as the ear hears them, never above -3 dB."""
    y=sosfilt(butter(1,500,'high',fs=R,output='sos'),x); w=int(R*.05); p=np.convolve(y**2,np.ones(w)/w)[:len(x)+w].max(); x=x*(10**(db/20)/np.sqrt(p+1e-12))*2.6; m=np.abs(x).max(); return x*min(1,.7/m)
if __name__=='__main__':
    out=sys.argv[1]; info=[]
    for name,make in (('original',cine),('oneui',oneui),('nothing',nothing),('ios',ios)):
        os.makedirs(f'{out}/{name}',exist_ok=True)
        for k,x in make().items():
            x=level(x,LOUD.get(k,-28)); live=np.nonzero(np.abs(x)>.0012)[0]; x=x[:live[-1]+1]; x=x[:int(R*MOST.get(k,1.3))]; f=min(len(x)//3,int(R*(.05 if k in MOST else .25))); x[-f:]*=np.cos(np.linspace(0,np.pi/2,f)); info.append((name,k,len(x)/R,np.abs(x).max()))
            subprocess.run(['ffmpeg','-v','error','-y','-f','f32le','-ar',str(R),'-ac','1','-i','-','-c:a','libvorbis','-q:a','5',f'{out}/{name}/{k}.ogg'],input=x.astype('<f4').tobytes(),check=True)
    for n in ('original','oneui','nothing','ios'): l=[i for i in info if i[0]==n]; print(n,len(l),'longest',max(l,key=lambda i:i[2])[1:3],'touch',[round(i[2],3) for i in l if i[1]=='touch'],'peak',round(max(i[3] for i in l),2))
