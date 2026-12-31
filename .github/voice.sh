# Puts the speech recognition of Zane into the app: sherpa-onnx (Apache 2.0) and Tiny Malaysian STT by Scicom (Apache 2.0). Fixed versions, checked by their sums.
set -e
A=app/src/main/assets/voice; mkdir -p $A app/libs; M=https://huggingface.co/Scicom-intl/Tiny-Malaysian-STT-Transducer/resolve/a6d179f82f3f0e923c2d412ec59f91d0e365f5c1/streaming/640ms
get(){ curl -fsSL --retry 5 -o "$1" "$2"; echo "$3  $1" | sha256sum -c -; }
get app/libs/sherpa-onnx.aar https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-2.0.3.aar 4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50
get $A/encoder.int8.onnx $M/encoder.int8.onnx 16de84e5cd876da3bcd1b49cd0ab237f21f0cf1e47429e6759fde185e1f3aa88
get $A/decoder.int8.onnx $M/decoder.int8.onnx 12fbd8698eb67826e445d6af595736a8d3c280a2db2941895a6d8302bfb1ec69
get $A/joiner.int8.onnx $M/joiner.int8.onnx 66c5fd7b7be781e3d9bcff50723de50b871afca3781d3a0de9776ad44d1a8ecd
get $A/tokens.txt $M/tokens.txt 7c10c5a4cb291dd6ebd65160973bcafd78daa69abc23ab0736c4fdaac20f4ee0
python3 - $A <<'PY'
import sys
d=sys.argv[1]; t=[l.rstrip('\n').rsplit(' ',1) for l in open(d+'/tokens.txt',encoding='utf8')]
open(d+'/bpe.vocab','w',encoding='utf8').write(''.join('%s\t%s\n'%(p,0 if p.startswith('<') else -float(i)) for p,i in t))
PY
cp .github/voice/words.txt $A/words.txt; curl -fsSL --retry 5 https://www.apache.org/licenses/LICENSE-2.0.txt -o $A/LICENSE.txt; ls -l $A
