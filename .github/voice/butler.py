# Makes what Zane can say, once, with the British voices of Kokoro-82M (Apache 2.0). Malay words are spelled out for it by espeak-ng.
import sherpa_onnx as s, soundfile as sf, numpy as np, os, re, subprocess, json, base64, gzip
K='kokoro-multi-lang-v1_0'; os.makedirs('out',exist_ok=True)
U=['kosong','satu','dua','tiga','empat','lima','enam','tujuh','lapan','sembilan']
def num(n): return U[n] if n<10 else 'sepuluh' if n==10 else 'sebelas' if n==11 else U[n-10]+' belas' if n<20 else U[n//10]+' puluh'+(' '+U[n%10] if n%10 else '') if n<100 else 'seratus'
P=dict(l.rstrip('\n').split('|',1) for l in open('.github/voice/phrases.txt',encoding='utf8') if '|' in l); P.update({str(n):num(n) for n in range(101)})
toks={l.rstrip('\n').rsplit(' ',1)[0] for l in open(K+'/tokens.txt',encoding='utf8')}; gb={}
for l in open(K+'/lexicon-gb-en.txt',encoding='utf8'):
    p=l.split(); gb.setdefault(p[0].lower(),p[1:])
EN='one nothing original home desktop media tablet app cinematic control center normal launcher turbo tab'.split(); OWN={'zane':'zˈAn','aircond':'ˈɛːkɒn','ui':'jˌuːˈI','ios':'ˌIˌQˈɛs','muzik':'mjˈuːzik','ok':'ˌQkˈA','auto':'ˈɔːtQ'}
with open('lexicon-ms.txt','w',encoding='utf8') as f:
    for w in sorted(set(re.findall('[a-z]+',' '.join(P.values()).lower()))):
        ipa=subprocess.run(['espeak-ng','-v','ms','-q','--ipa',w],capture_output=True,text=True).stdout.strip().replace('\u200d','').replace('r','ɾ')
        ph=list(OWN[w]) if w in OWN else gb[w] if w in EN and w in gb else [c for c in ipa if c in toks]; f.write(w+' '+' '.join(ph)+'\n')
t=s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(kokoro=s.OfflineTtsKokoroModelConfig(model=K+'/model.onnx',voices=K+'/voices.bin',tokens=K+'/tokens.txt',data_dir=K+'/espeak-ng-data',lexicon='lexicon-ms.txt',lang=''),num_threads=4)))
for n,i in dict(daniel=24,fable=25,george=26,lewis=27).items():
    idx={}; blob=b''; total=0
    for k,x in P.items():
        a=t.generate(x if len(x)>1 else x+'.',sid=i,speed=.97); y=np.asarray(a.samples,dtype='float32')
        if len(y)<400: print('EMPTY',n,k); continue
        loud=np.where(abs(y)>.012)[0]; y=y[max(0,loud[0]-360):loud[-1]+1200]; y=y/max(1e-3,abs(y).max())*.8; y[-480:]*=np.linspace(1,0,480); total+=len(y)/a.sample_rate; sf.write('c.wav',y,a.sample_rate)
        subprocess.run('ffmpeg -loglevel error -y -i c.wav -ac 1 -ar 24000 -c:a libopus -b:a 28k -application voip c.ogg',shell=True,check=True); b=open('c.ogg','rb').read(); idx[k]=[len(blob),len(b)]; blob+=b
    h=json.dumps(idx,separators=(',',':')).encode(); pak=len(h).to_bytes(4,'big')+h+blob; print('PAK',n,len(idx),round(total,1),'s',len(pak))
    b=base64.b64encode(pak).decode()
    for j in range(0,len(b),30000): print('CLIP',n,b[j:j+30000])
