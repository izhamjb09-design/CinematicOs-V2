import sherpa_onnx as s, soundfile as sf, numpy as np, os
K='kokoro-multi-lang-v1_0'; os.makedirs('out',exist_ok=True)
def make(lang,lex=''): return s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(kokoro=s.OfflineTtsKokoroModelConfig(model=K+'/model.onnx',voices=K+'/voices.bin',tokens=K+'/tokens.txt',data_dir=K+'/espeak-ng-data',lexicon=lex,lang=lang),num_threads=4)))
EN='Good evening. I am Zane. The air conditioner is now at twenty three degrees. How may I help you?'; MS='Selamat malam. Saya Zane. Aircond dah ditutup. Pemasa sepuluh minit dah bermula. Nak apa lagi?'
import subprocess,re
toks={l.rstrip('\n').rsplit(' ',1)[0] for l in open(K+'/tokens.txt',encoding='utf8')}; gb={}
for l in open(K+'/lexicon-gb-en.txt',encoding='utf8'):
    p=l.split(); gb.setdefault(p[0].lower(),p[1:])
with open('lexicon-ms.txt','w',encoding='utf8') as f:
    for w in sorted(set(re.findall('[a-z]+',MS.lower()))):
        ipa=subprocess.run(['espeak-ng','-v','ms','-q','--ipa',w],capture_output=True,text=True).stdout.strip().replace('\u200d','').replace('r','ɾ')
        ph=gb['zane'] if w=='zane' and 'zane' in gb else list('zˈAn') if w=='zane' else list('ˈɛːkɒn') if w=='aircond' else [c for c in ipa if c in toks]
        print('WORD',w,ipa,''.join(ph)); f.write(w+' '+' '.join(ph)+'\n')
for lang,lex,text in (('en',K+'/lexicon-gb-en.txt',EN),('ms','lexicon-ms.txt',MS)):
    t=make('',lex)
    for n,i in dict(daniel=24,fable=25,george=26,lewis=27).items():
        a=t.generate(text,sid=i,speed=.95); x=np.asarray(a.samples,dtype='float32'); print('MADE',lang,n,len(x)); sf.write('out/%s_%s.wav'%(n,lang),x,a.sample_rate)
