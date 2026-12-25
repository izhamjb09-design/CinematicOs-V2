// Finds the channel number behind an official handle and shows the name, size and newest videos YouTube itself reports.
const H = { x: ['didiandfriendsmalaysia','omarhanalagukanakkanakislam','shaunthesheepofficial','lescopaque','LesCopaqueOfficial','lescopaqueproduction','LesCopaqueProductionSdnBhd','upinipinofficial','UpinIpinOfficial','Blippi','pocoyo'] };
const get = async (u) => { for (let i = 0; i < 4; i++) { try { const r = await fetch(u, { headers: { 'accept-language': 'en', cookie: 'SOCS=CAI' } }); if (r.status < 500) return [r.status, await r.text()]; } catch (e) {} await new Promise(f => setTimeout(f, 1500)); } return [0, '']; };
(async () => { for (const [k, list] of Object.entries(H)) for (const h of list) {
  const [s, t] = await get('https://www.youtube.com/@' + h);
  const id = (t.match(/"externalId":"(UC[\w-]{22})"/) || t.match(/channel_id=(UC[\w-]{22})/) || [])[1] || '';
  const safe = (t.match(/"isFamilySafe":(\w+)/) || [])[1], subs = (t.match(/([\d.]+[KMB]?) subscribers/) || [])[1];
  const [fs, f] = id ? await get('https://www.youtube.com/feeds/videos.xml?playlist_id=UULF' + id.slice(2)) : [0, ''];
  const names = [...f.matchAll(/<entry>[\s\S]*?<title>(.*?)<\/title>[\s\S]*?<published>(.{10})/g)].slice(0, 3).map(m => m[2] + ' ' + m[1].slice(0, 60));
  const author = (f.match(/<author>\s*<name>(.*?)<\/name>/) || [])[1];
  console.log('KID ' + [k, '@' + h, s, id, author, 'subs ' + subs, 'safe ' + safe, 'verified ' + /"(CHECK_CIRCLE_FILLED|BADGE_STYLE_TYPE_VERIFIED)/.test(t), 'feed ' + fs, names.join(' ; ')].join(' | '));
}
for (const u of ['https://lescopaque.com/', 'https://www.lescopaque.com/', "https://en.wikipedia.org/wiki/Les'_Copaque_Production", 'https://en.wikipedia.org/wiki/Upin_%26_Ipin']) { const [s, t] = await get(u); console.log('LINK ' + u + ' ' + s + ' ' + [...new Set(t.match(/youtube\.com\/(?:@|channel\/|user\/|c\/)[\w.%-]+/g) || [])].join(' ')); }
const { execFileSync } = require('child_process');
for (const [n, a] of [['android', 'Mozilla/5.0 (Linux; Android 12; DBY-W09) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36'], ['androidphone', 'Mozilla/5.0 (Linux; Android 12; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36'], ['desktop', 'Mozilla/5.0 (X11; Linux x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36']]) {
  try { const o = execFileSync('google-chrome', ['--headless=new', '--no-sandbox', '--virtual-time-budget=15000', '--user-agent=' + a, '--dump-dom', 'https://www.youtubekids.com/'], { encoding: 'utf8', timeout: 60000, maxBuffer: 9e7, stdio: ['ignore', 'pipe', 'ignore'] });
    const body = o.replace(/<script[\s\S]*?<\/script>|<style[\s\S]*?<\/style>/g, ' ').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').slice(0, 300); console.log('SITE ' + n + ' | ' + ((o.match(/<link rel="canonical" href="(.*?)"/) || [])[1]) + ' | ' + body); } catch (e) { console.log('SITE ' + n + ' ' + String(e).slice(0, 150)); } }
})();
