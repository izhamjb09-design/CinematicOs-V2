import sherpa_onnx as s, soundfile as sf, sys
v,l,o=sys.argv[1:]; t=s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=v+'/id_ID-news_tts-medium.onnx',tokens=v+'/tokens.txt',data_dir=v+'/espeak-ng-data',lexicon=''))))
a=t.generate(l); sf.write(o,a.samples,a.sample_rate)
