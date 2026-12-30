import sherpa_onnx as s, soundfile as sf, numpy as np
def make(m,t,d=''): return s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=m,tokens=t,data_dir=d,lexicon=''))))
V='vits-piper-en_US-lessac-medium'; ms=make('zlm/model.onnx','zlm/tokens.txt'); en=make(V+'/en_US-lessac-medium.onnx',V+'/tokens.txt',V+'/espeak-ng-data')
def say(t,x): a=t.generate(x); return np.asarray(a.samples,dtype='float32'),a.sample_rate
for i,l in enumerate(open('.github/voice/say.txt').read().split('\n')):
    if not l.strip(): continue
    n='%02d_%s'%(i+1,l.replace(' ','-'))
    for sp in ('zane','zein'):
        if sp=='zein' and 'zane' not in l: continue
        a,r=say(ms,l.replace('zane',sp)); sf.write('w/%s_ms-%s.wav'%(n,sp),a,r); print('WAV',n,len(a),r)
    if 'zane' in l and len(l.split())<3: a,r=say(en,l.replace('zane','Zane')+'.'); sf.write('w/%s_en.wav'%n,a,r)
