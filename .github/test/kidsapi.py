# Test emulator only: answers like the YouTube Data API for a made-up key, and serves the launcher's player page twice,
# once with YouTube's real player and once with a stand-in whose states can be checked without YouTube.
import http.server, json, re, urllib.parse, urllib.request, zlib
PAGE = open('kids-page/index.html', encoding='utf8').read()
STAND = '''var YT={Player:function(id,o){var e=document.getElementById(id),c=document.createElement('canvas'),x=c.getContext('2d'),t=0,on=false,s=this;c.width=1280;c.height=720;c.style='width:100%;height:100%';e.appendChild(c);
function draw(){x.fillStyle='hsl('+(t*7%360)+',45%,35%)';x.fillRect(0,0,1280,720);x.fillStyle='#fff';x.font='60px sans-serif';x.fillText('UJIAN '+o.videoId,80,330);x.fillText((on?'MAIN ':'JEDA ')+t.toFixed(0)+'s',80,430)}
function st(v){draw();o.events.onStateChange({data:v})}s.playVideo=function(){on=true;st(1)};s.pauseVideo=function(){on=false;st(2)};s.stopVideo=function(){on=false};draw();
setInterval(function(){if(on){t+=.5;draw();if(t>=75){on=false;st(0)}}},500);setTimeout(function(){o.events.onReady({})},600)}};setTimeout(onYouTubeIframeAPIReady,50);'''
def feed():
    try: return re.findall(r'<yt:videoId>([\w-]{11})', urllib.request.urlopen('https://www.youtube.com/feeds/videos.xml?playlist_id=UULFPlwvN0w4qFSP1FllALB92w', timeout=10).read().decode())[:3]
    except Exception: return ['XqZsoesa55w']
class H(http.server.BaseHTTPRequestHandler):
    def send(self, code, body, kind='application/json'):
        b = body.encode(); self.send_response(code); self.send_header('Content-Type', kind + '; charset=utf-8'); self.send_header('Content-Length', str(len(b))); self.end_headers(); self.wfile.write(b)
    def do_GET(self):
        u = urllib.parse.urlparse(self.path); q = dict(urllib.parse.parse_qsl(u.query)); print('API', self.path[:120], flush=True)
        if u.path == '/real/': return self.send(200, PAGE, 'text/html')
        if u.path == '/stub/': return self.send(200, PAGE.replace('https://www.youtube.com/iframe_api', '/stub/yt.js'), 'text/html')
        if u.path == '/stub/yt.js': return self.send(200, STAND, 'text/javascript')
        if self.headers.get('X-goog-api-key') != 'KUNCIUJI': return self.send(400, json.dumps({'error': {'code': 400, 'message': 'API key not valid. Please pass a valid API key.', 'errors': [{'reason': 'badRequest'}]}}))
        if u.path == '/v3/videos': return self.send(200, json.dumps({'items': [{'id': i, 'snippet': {'title': 'Baby Shark (ujian)' if i == 'XqZsoesa55w' else 'Video ujian ' + i, 'channelTitle': ''}, 'status': {'madeForKids': zlib.crc32(i.encode()) % 6 != 0 or i == 'XqZsoesa55w', 'embeddable': True, 'privacyStatus': 'public'}} for i in q['id'].split(',') if i != 'aaaaaaaaaaa']}))
        if u.path == '/v3/playlists': return self.send(200, json.dumps({'items': [{'snippet': {'title': 'Playlist ujian'}}]}))
        if u.path == '/v3/playlistItems': return self.send(200, json.dumps({'items': [{'contentDetails': {'videoId': i}} for i in feed()]}))
        self.send(404, '{}')
    def log_message(self, *a): pass
http.server.ThreadingHTTPServer(('0.0.0.0', 8099), H).serve_forever()
