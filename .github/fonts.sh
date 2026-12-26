# Puts the open fonts (SIL Open Font License) of the widgets and clocks into the app. Taken from the Google Fonts collection when the app is built.
set -e
D=app/src/main/assets/fonts; mkdir -p $D
B=https://raw.githubusercontent.com/google/fonts/main/ofl
get(){ curl -fsSL --retry 4 -o "$D/$1.ttf" "$B/$2"; h=$(head -c4 "$D/$1.ttf" | xxd -p); [ "$h" = 00010000 ] || { echo "$1 is no font: $h"; exit 1; }; }
get inter 'inter/Inter%5Bopsz,wght%5D.ttf'; get montserrat 'montserrat/Montserrat%5Bwght%5D.ttf'; get quicksand 'quicksand/Quicksand%5Bwght%5D.ttf'; get oswald 'oswald/Oswald%5Bwght%5D.ttf'; get bebas-400 'bebasneue/BebasNeue-Regular.ttf'
get playfair 'playfairdisplay/PlayfairDisplay%5Bwght%5D.ttf'; get cormorant 'cormorantgaramond/CormorantGaramond%5Bwght%5D.ttf'; get vt323-400 'vt323/VT323-Regular.ttf'; get orbitron 'orbitron/Orbitron%5Bwght%5D.ttf'; get doto 'doto/Doto%5BROND,wght%5D.ttf'; get caveat 'caveat/Caveat%5Bwght%5D.ttf'
get poppins-300 poppins/Poppins-Light.ttf; get poppins-500 poppins/Poppins-Medium.ttf; get poppins-700 poppins/Poppins-Bold.ttf; get spacemono-400 spacemono/SpaceMono-Regular.ttf; get spacemono-700 spacemono/SpaceMono-Bold.ttf
for f in inter montserrat quicksand oswald bebasneue playfairdisplay cormorantgaramond vt323 orbitron doto caveat poppins spacemono; do curl -fsSL --retry 4 "$B/$f/OFL.txt" -o "$D/OFL-$f.txt"; done
ls -la $D
