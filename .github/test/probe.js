// Checks which official videos YouTube lets other apps play, with the same page the launcher uses
const ch = { viu: 'UCHCwqz2P5b8MMCx1z8N96fg', iqiyi: 'UChb0JSDGfsffclCj_VfgyMA', netflix: 'UCWOA1ZGywLbqmigxE4Qlvuw', wb: 'UCjmJDM5pRKbUlVIzDYYWb6g', sony: 'UCz97F7dMxBNOfGYu3rx8aCw', uni: 'UCq0OueAsdxH6b8nyAspwViw' };
const O = 'https://com.cinematic.os';
const page = id => `<!doctype html><meta name="referrer" content="strict-origin-when-cross-origin"><div id=p style="width:900px;height:506px"></div><script>
var log=[];function onYouTubeIframeAPIReady(){new YT.Player('p',{width:900,height:506,videoId:'${id}',host:'https://www.youtube.com',playerVars:{playsinline:1,rel:0,fs:0,mute:1,autoplay:1,origin:'${O}'},events:{onReady:e=>{log.push('ready');e.target.mute();e.target.playVideo()},onStateChange:e=>log.push('s'+e.data),onError:e=>log.push('ERR'+e.data)}})}</script><script src="https://www.youtube.com/iframe_api"></script>`;
(async () => {
  const W = /trailer|teaser|treler|first look|sneak peek|preview|promo|预告|預告/i;
  for (const [n, c] of Object.entries(ch)) for (const u of ['playlist_id=UULF' + c.slice(2), 'channel_id=' + c]) for (let i = 0; i < 8; i++) {
    const r = await fetch('https://www.youtube.com/feeds/videos.xml?' + u); const x = await r.text();
    const list = [...x.matchAll(/<entry>[\s\S]*?<yt:videoId>(.*?)<[\s\S]*?<title>(.*?)<[\s\S]*?<link rel="alternate" href="(.*?)"[\s\S]*?<published>(.*?)</g)];
    if (list.length || i == 7) { console.log('FEED', n, u.slice(0, 16), 'try', i, r.status, list.length, 'shorts', list.filter(m => m[3].includes('/shorts/')).length, 'trailers', list.filter(m => W.test(m[2])).length, 'oldest', (list.at(-1) || [])[4]); if (u[0] == 'p') for (const m of list) console.log('VID', n, W.test(m[2]) ? 'T' : '-', m[2].slice(0, 90)); }
    if (list.length) break; await new Promise(r => setTimeout(r, 2000));
  }
})();
