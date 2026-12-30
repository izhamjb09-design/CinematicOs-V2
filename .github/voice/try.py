import sherpa_onnx, soundfile as sf, sys, glob, numpy as np, time
d=sys.argv[1]
off='full' in d
if off: r=sherpa_onnx.OfflineRecognizer.from_transducer(tokens=d+'/tokens.txt',encoder=d+'/encoder.int8.onnx',decoder=d+'/decoder.int8.onnx',joiner=d+'/joiner.int8.onnx',num_threads=1,sample_rate=16000,feature_dim=80,decoding_method='greedy_search')
else: r=sherpa_onnx.OnlineRecognizer.from_transducer(tokens=d+'/tokens.txt',encoder=glob.glob(d+'/encoder*')[0],decoder=glob.glob(d+'/decoder*')[0],joiner=glob.glob(d+'/joiner*')[0],num_threads=1,sample_rate=16000,feature_dim=80,decoding_method='greedy_search')
for f in sorted(glob.glob(sys.argv[2]+'/*.wav')):
    try: x,sr=sf.read(f,dtype='float32')
    except Exception: print('EMPTY',f); continue
    if len(x)<1000: print('EMPTY',f); continue
    x=x if x.ndim==1 else x[:,0]
    if sr!=16000: n=int(len(x)*16000/sr); x=np.interp(np.arange(n)*sr/16000,np.arange(len(x)),x).astype('float32')
    t=time.time(); s=r.create_stream(); s.accept_waveform(16000,np.concatenate([np.zeros(4800,'float32'),x,np.zeros(16000,'float32')])); off or s.input_finished()
    if off: r.decode_stream(s); print('HEARD',f.split('/')[-1],'|',s.result.text,'| %.2fs of %.1fs'%(time.time()-t,len(x)/16000),flush=True); continue
    while r.is_ready(s): r.decode_stream(s)
    print('HEARD',f.split('/')[-1],'|',r.get_result(s),'| %.2fs of %.1fs'%(time.time()-t,len(x)/16000),flush=True)
