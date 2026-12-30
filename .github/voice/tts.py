import sherpa_onnx as s, soundfile as sf, numpy as np
def make(m,t,x=''): return s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=m,tokens=t,lexicon=x))))
import glob
V='vits-vctk'; ms=make('zlm/model.onnx','zlm/tokens.txt'); en=make(glob.glob(V+'/*.int8.onnx')[0],V+'/tokens.txt',V+'/lexicon.txt')
def say(t,x,**k): a=t.generate(x,**k); return np.asarray(a.samples,dtype='float32'),a.sample_rate
for i,l in enumerate(open('.github/voice/say.txt').read().split('\n')):
    if not l.strip(): continue
    n='%02d_%s'%(i+1,l.replace(' ','-'))
    for sp in ('zane','zen','zein'):
        if sp!='zane' and 'zane' not in l: continue
        a,r=say(ms,l.replace('zane',sp)); sf.write('w/%s_ms-%s.wav'%(n,sp),a,r)
    if i<2:
        for k in range(0,100,9):
            a,r=say(en,l.replace('zane','Zane')+'.',sid=k)
            if len(a)>1000: sf.write('w/%s_en%02d.wav'%(n,k),a,r)
