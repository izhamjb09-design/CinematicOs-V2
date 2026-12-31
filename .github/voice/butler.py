import sherpa_onnx as s, soundfile as sf, numpy as np, os
K='kokoro-multi-lang-v1_0'; os.makedirs('out',exist_ok=True)
def make(lang,lex=''): return s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(kokoro=s.OfflineTtsKokoroModelConfig(model=K+'/model.onnx',voices=K+'/voices.bin',tokens=K+'/tokens.txt',data_dir=K+'/espeak-ng-data',lexicon=lex,lang=lang),num_threads=4)))
EN='Good evening. I am Zane. The air conditioner is now at twenty three degrees. How may I help you?'; MS='Selamat malam. Saya Zane. Aircond dah ditutup. Pemasa sepuluh minit dah bermula. Nak apa lagi?'
for lang,lex,text in (('en-gb',K+'/lexicon-gb-en.txt',EN),('ms','',MS)):
    t=make(lang,lex)
    for n,i in dict(daniel=24,fable=25,george=26,lewis=27).items():
        a=t.generate(text,sid=i,speed=.95); x=np.asarray(a.samples,dtype='float32'); print('MADE',lang,n,len(x)/a.sample_rate,float(abs(x).max())); sf.write('out/%s_%s.wav'%(n,lang[:2]),x,a.sample_rate)
