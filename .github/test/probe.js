// Checks which official videos YouTube lets other apps play, with the same page the launcher uses
const { chromium } = require('playwright');
const ch = { viu: 'UCHCwqz2P5b8MMCx1z8N96fg', iqiyi: 'UChb0JSDGfsffclCj_VfgyMA', netflix: 'UCWOA1ZGywLbqmigxE4Qlvuw', wb: 'UCjmJDM5pRKbUlVIzDYYWb6g', sony: 'UCz97F7dMxBNOfGYu3rx8aCw', uni: 'UCq0OueAsdxH6b8nyAspwViw' };
const O = 'https://com.cinematic.os';
const page = id => `<!doctype html><meta name="referrer" content="strict-origin-when-cross-origin"><div id=p style="width:900px;height:506px"></div><script>
var log=[];function onYouTubeIframeAPIReady(){new YT.Player('p',{width:900,height:506,videoId:'${id}',host:'https://www.youtube.com',playerVars:{playsinline:1,rel:0,fs:0,mute:1,autoplay:1,origin:'${O}'},events:{onReady:e=>{log.push('ready');e.target.mute();e.target.playVideo()},onStateChange:e=>log.push('s'+e.data),onError:e=>log.push('ERR'+e.data)}})}</script><script src="https://www.youtube.com/iframe_api"></script>`;
(async () => {
  const b = await chromium.launch({ channel: 'chrome', args: ['--autoplay-policy=no-user-gesture-required'] });
  for (const [n, c] of Object.entries(ch)) {
    const xml = await (await fetch('https://www.youtube.com/feeds/videos.xml?channel_id=' + c)).text();
    const list = [...xml.matchAll(/<entry>[\s\S]*?<yt:videoId>(.*?)<[\s\S]*?<title>(.*?)<[\s\S]*?<link rel="alternate" href="(.*?)"/g)].map(m => ({ id: m[1], t: m[2], short: m[3].includes('/shorts/') }));
    console.log('==', n, list.length, 'shorts', list.filter(v => v.short).length);
    let k = 0;
    for (const v of list) {
      const o = await fetch('https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v=' + v.id);
      let r = '';
      if (!v.short && k++ < 4) {
        const p = await b.newPage(); await p.route(O + '/**', x => x.fulfill({ contentType: 'text/html', body: page(v.id) }));
        await p.goto(O + '/'); await p.waitForTimeout(9000); r = (await p.evaluate('log')).join(',');
        const f = p.frames().find(f => f.url().includes('/embed/')); r += ' | ' + (f ? (await f.evaluate(() => (document.querySelector('.ytp-error') || {}).innerText || '').catch(() => '?')).replace(/\n/g, ' ').slice(0, 160) : 'no frame'); await p.close();
      }
      console.log(v.id, 'oembed', o.status, v.short ? 'SHORT' : '', v.t.slice(0, 60), '=>', r);
    }
  }
  await b.close();
})();
