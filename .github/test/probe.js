// Checks which official videos YouTube lets other apps play, with the same page the launcher uses
const { chromium } = require('playwright');
const ch = { viu: 'UCHCwqz2P5b8MMCx1z8N96fg', iqiyi: 'UChb0JSDGfsffclCj_VfgyMA', netflix: 'UCWOA1ZGywLbqmigxE4Qlvuw', wb: 'UCjmJDM5pRKbUlVIzDYYWb6g', sony: 'UCz97F7dMxBNOfGYu3rx8aCw', uni: 'UCq0OueAsdxH6b8nyAspwViw' };
const O = 'https://com.cinematic.os';
const page = id => `<!doctype html><meta name="referrer" content="strict-origin-when-cross-origin"><div id=p style="width:900px;height:506px"></div><script>
var log=[];function onYouTubeIframeAPIReady(){new YT.Player('p',{width:900,height:506,videoId:'${id}',host:'https://www.youtube.com',playerVars:{playsinline:1,rel:0,fs:0,mute:1,autoplay:1,origin:'${O}'},events:{onReady:e=>{log.push('ready');e.target.mute();e.target.playVideo()},onStateChange:e=>log.push('s'+e.data),onError:e=>log.push('ERR'+e.data)}})}</script><script src="https://www.youtube.com/iframe_api"></script>`;
(async () => {
  const b = await chromium.launch({ channel: 'chrome', args: ['--autoplay-policy=no-user-gesture-required'] });
  const see = async (label, id, origin, url) => {
    const p = await b.newPage(); await p.route(origin + '/**', x => x.fulfill({ contentType: 'text/html', body: page(id).replaceAll(O, origin) }));
    await p.goto(url || origin + '/'); await p.waitForTimeout(10000);
    const f = p.frames().find(f => f.url().includes('/embed/')) || p.mainFrame();
    const log = await p.evaluate('typeof log=="undefined"?"":log.join(",")').catch(() => '?');
    const text = await f.evaluate(() => { let r; try { r = document.getElementById('movie_player').getPlayerResponse().playabilityStatus } catch (e) {} return JSON.stringify(r || {}).slice(0, 500) + ' || ' + (document.body.innerText || '').slice(0, 300) }).catch(e => String(e).slice(0, 100));
    console.log('SEE', label, id, log, text.replace(/\n/g, ' ')); await p.close();
  };
  await see('control', 'M7lc1UVf-VE', O);
  await see('control-other-origin', 'M7lc1UVf-VE', 'https://example.org');
  await see('sony', 'yW3DHx51x-o', O);
  await see('watch-page', 'M7lc1UVf-VE', O, 'https://www.youtube.com/watch?v=M7lc1UVf-VE');
  for (const [n, c] of Object.entries(ch)) for (let i = 0; i < 4; i++) {
    const r = await fetch('https://www.youtube.com/feeds/videos.xml?channel_id=' + c); const x = await r.text();
    const list = [...x.matchAll(/<entry>[\s\S]*?<yt:videoId>(.*?)<[\s\S]*?<title>(.*?)<[\s\S]*?<link rel="alternate" href="(.*?)"/g)];
    console.log('FEED', n, i, r.status, list.length);
    if (list.length) { if (n === 'viu' || n === 'iqiyi' || n === 'netflix') for (const m of list) { const o = await fetch('https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v=' + m[1]); console.log('VID', n, m[1], o.status, m[3].includes('/shorts/') ? 'SHORT' : '', m[2].slice(0, 80)); } break; }
    await new Promise(r => setTimeout(r, 2500));
  }
  await b.close();
})();
