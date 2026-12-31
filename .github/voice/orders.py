import sherpa_onnx as s, soundfile as sf, numpy as np, sys
t=s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model='zlm/model.onnx',tokens='zlm/tokens.txt',lexicon=''))))
for n,l in dict(a='hai ava pasang pemasa sepuluh minit',b='sejukkan sikit',c='hai ava',d='mod belajar',f='hai ava mod belajar',e='saya pergi ke kedai beli susu').items():
    a=t.generate(l); x=np.asarray(a.samples,dtype='float32'); k=np.random.default_rng(1).normal(0,.002,16000*3+len(x)).astype('float32'); k[32000:32000+len(x)]+=x*.8; sf.write(sys.argv[1]+'/%s.wav'%n,k,16000,subtype='PCM_16')
