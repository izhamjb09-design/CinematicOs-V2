# Spoken orders for the test: the name by an English voice with many speakers, the order by a Malay one. Shows how often the name is written so that it counts.
import sherpa_onnx as s, soundfile as sf, numpy as np, sys, glob, re
def make(m,t,x=''): return s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=m,tokens=t,lexicon=x))))
ms=make('zlm/model.onnx','zlm/tokens.txt'); V='vits-vctk'; en=make(glob.glob(V+'/*.int8.onnx')[0],V+'/tokens.txt',V+'/lexicon.txt'); d='app/src/main/assets/voice'
r=s.OnlineRecognizer.from_transducer(tokens=d+'/tokens.txt',encoder=d+'/encoder.int8.onnx',decoder=d+'/decoder.int8.onnx',joiner=d+'/joiner.int8.onnx',num_threads=2,sample_rate=16000,feature_dim=80,decoding_method='modified_beam_search',hotwords_file=d+'/words.txt',hotwords_score=3.0,modeling_unit='bpe',bpe_vocab=d+'/bpe.vocab')
def say(t,x,**k):
    a=t.generate(x,**k); y=np.asarray(a.samples,dtype='float32'); n=int(len(y)*16000/a.sample_rate); return np.interp(np.arange(n)*a.sample_rate/16000,np.arange(len(y)),y).astype('float32') if n else np.zeros(1,'float32')
def hear(x):
    q=r.create_stream(); q.accept_waveform(16000,np.concatenate([np.zeros(4800,'float32'),x,np.zeros(16000,'float32')])); q.input_finished()
    while r.is_ready(q): r.decode_stream(q)
    return r.get_result(q)
def put(n,x): k=np.random.default_rng(1).normal(0,.002,16000*3+len(x)).astype('float32'); k[32000:32000+len(x)]+=x*.8; sf.write(sys.argv[1]+'/%s.wav'%n,k,16000,subtype='PCM_16')
good=[]
for form in ('Hey Zane.','Zane.','Hello Zane.','Okay Zane.'):
    for k in range(0,109,6):
        x=say(en,form,sid=k); t=hear(x); print('NAME',form,k,'|',t)
        if form=='Hey Zane.' and re.match(r'(hey|hei|hai|hi)\W+(zane|zen|zain|zein|zan|jane|jain|sain|saint|jin|xin|sayne)\b',t.lower()): good.append((k,x))
name=good[0][1] if good else say(en,'Hey Zane.',sid=0); print('NAME good',[k for k,_ in good])
gap=np.zeros(2400,'float32')
for n,l in dict(a='pasang pemasa sepuluh minit',b='sejukkan sikit',d='mod belajar',f='mod belajar',e='saya pergi ke kedai beli susu').items():
    x=say(ms,l); x=np.concatenate([name,gap,x]) if n in 'af' else x; print('ORDER',n,'|',hear(x)); put(n,x)
put('c',name)
