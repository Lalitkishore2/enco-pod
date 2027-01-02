// From the repository root run "node website/build.mjs". No build dependencies.
import {copyFileSync as copy, cpSync, mkdirSync, readFileSync as read, writeFileSync as write} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {createHash} from 'node:crypto';
import {resolve} from 'node:path';
process.chdir(fileURLToPath(new URL('../', import.meta.url)));
const repo = 'https://github.com/Lalitkishore2/enco-pod';
const home = (process.env.SITE_URL || 'https://lalitkishore2.github.io/enco-pod').replace(/\/$/,'');
if (!/^https:\/\/[a-z0-9.-]+(\/[a-z0-9_-]+)*$/i.test(home)) throw Error('Invalid site URL');
const output = resolve('dist');
const bundle = process.argv.includes('--bundle');
mkdirSync(output, {recursive:true});
const hash = '8e59ee0bc33ed44c925b7be6d60cdcf722e42f6ba14660f24b0a9dfdff1e8c70';
const build = 20;
const tag = 'v0.1.6-beta.' + build;
const apk = 'Enco-Pod-0.1.6-beta-' + build + '.apk';
const mirror = repo + '/releases/download/' + tag + '/' + apk;
const source = 'release/Android-build-' + build + '/' + apk;
if (bundle && createHash('sha256').update(read(source)).digest('hex') !== hash) {
  throw Error('APK does not match release');
}
const escape = value => value.replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;');
// Keep the directory browsable without JavaScript, even from a saved copy.
const brands = new Map();
const names = new Set();
for (const row of read('android/app/src/main/assets/models.tsv','utf8').trimEnd().split(/\r?\n/).slice(1)) {
  const [brand, kind, models, detail, support, extra] = row.split('\t');
  if (!brand || !models || (!detail && support !== 'Phone controls') || extra !== undefined ||
      !['Earbuds','Headphones','Neckbands','Speakers'].includes(kind) ||
      !['Device settings','Battery only','Phone controls'].includes(support)) throw Error('Invalid model row: '+row);
  if (!brands.has(brand)) brands.set(brand,[]);
  for (const model of models.split('|')) {
    const name = brand+' '+model;
    if (!model.trim() || model !== model.trim() || names.has(name.toLowerCase())) throw Error('Invalid or duplicate model: '+name);
    names.add(name.toLowerCase());
    brands.get(brand).push({name,kind,support,detail});
  }
}
const compare = new Intl.Collator('en',{numeric:true,sensitivity:'base'}).compare;
const directory = [...brands].sort(([a],[b]) => compare(a,b)).map(([brand,entries]) => {
  const items = entries.sort((a,b) => compare(a.kind,b.kind) || compare(a.name,b.name))
    .map(({kind,name,support,detail}) =>
      `<li><b>${escape(name)}</b><small>${kind}</small><span>${support}</span>${detail ? '<p>'+escape(detail)+'</p>' : ''}</li>`).join('\n');
  return `<details><summary>${escape(brand)} <small>${entries.length}</small></summary><ul>${items}</ul></details>`;
}).join('\n');
const fields = {
  MODEL_LIST:directory,
  MODEL_COUNT:names.size,
  BRAND_COUNT:brands.size,
  HOME:home, SOURCE:repo,
  REPORT:repo + '/issues/new?template=device-report.yml',
  IOS:repo + '/tree/main/ios',
  WINDOWS:repo + '/tree/main/windows',
  RELEASE:repo + '/releases/tag/' + tag,
  APK_FILE:apk,
  APK_LABEL:'Build ' + build + ' · 3.33 MB',
  APK:bundle ? apk : mirror,
  BACKUP:bundle ? '<a href="'+mirror+'">GitHub mirror</a>' : ''
};
for (const file of ['brand.svg','buds.webp','buds-small.webp','tuning.webp','transfer.webp','style.css','app.js','share.jpg']) {
  copy('website/'+file,'dist/'+file);
}
copy('website/models.js','dist/models.js');
copy('android/app/src/main/res/font/manrope.ttf','dist/manrope.ttf');
copy('android/app/src/main/res/raw/manrope_license.txt','dist/manrope-license.txt');
cpSync('website/player','dist/player',{recursive:true});
const page = read('website/index.html','utf8').replace(/\{\{([A-Z_]+)\}\}/g, (_, key) => {
  if (!Object.hasOwn(fields,key)) throw Error('Missing site field ' + key);
  return fields[key];
});
write('dist/index.html',page);
const issues = repo.slice('https://'.length) + '/issues';
const policy = read('android/app/src/main/res/raw/privacy.txt','utf8')
  .trim().split(/\r?\n\r?\n/).map(section => {
    const [title, ...lines] = section.split(/\r?\n/);
    const body = escape(lines.join(' ')).replace(issues, '<a href="https://' + issues + '">' + issues + '</a>');
    return '<section><h2>' + escape(title) + '</h2><p>' + body + '</p></section>';
  }).join('\n');
mkdirSync('dist/privacy',{recursive:true});
write('dist/privacy/index.html',`<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Android privacy policy · Enco Pod</title>
<link rel="canonical" href="${home}/privacy/">
<link rel="icon" href="../brand.svg">
<style>
@font-face{font-family:Manrope;src:url(../manrope.ttf);font-display:swap}
body{margin:auto;padding:2rem 6vw 5rem;max-width:42rem;background:#101012;color:#f7f7f8;font:1.06rem/1.7 Manrope,sans-serif}
header{display:flex;gap:1rem;align-items:center;justify-content:space-between}
a{color:inherit;text-underline-offset:.22em;overflow-wrap:anywhere}
header a:first-child{font-weight:750;text-decoration:none}img{vertical-align:middle;margin-right:.55rem}
h1{font-size:clamp(2rem,6vw,3.4rem);letter-spacing:-.04em;line-height:1.12;margin:4rem 0 2rem}
h2{font-size:1.24rem;margin:2rem 0 .4rem}p{color:#c8c8cf;margin:0}
section{border-top:1px solid #303034;margin-top:2rem}
</style></head><body>
<header><a href="../"><img src="../brand.svg" width="28" height="28" alt="">Enco Pod</a><a href="../player/">Web player</a></header>
<main><h1>Privacy policy</h1>
${policy}
</main></body></html>\n`);
const player = read('web/index.html','utf8');
const core = player.match(/<script>([\s\S]*?)<\/script>/)?.[1];
if (!core?.includes('function buildGraph(') || !core.includes('function encodeProfile(')) throw Error('No EQ engine found');
write('dist/sound.js',core);
const hosted = player
  .replace('img-src blob:',"worker-src 'self'; manifest-src 'self'; img-src 'self' blob:")
  .replace('<link rel="icon" href="data:,">', [
   '<link rel="icon" href="icon-192.png">',
   '<link rel="apple-touch-icon" href="icon-180.png">',
   '<link rel="manifest" href="app.webmanifest">',
   '<meta name="apple-mobile-web-app-title" content="Enco Pod">',
   '<meta name="mobile-web-app-capable" content="yes">'
  ].join('\n'))
  .replace('</body>', `<script>
if ('serviceWorker' in navigator) {
  navigator.serviceWorker.register('./sw.js',{updateViaCache:'none'}).catch(()=>{});
}
</script></body>`);
write('dist/player/index.html',hosted);
const version = createHash('sha256').update(hosted).digest('hex').slice(0,16);
const worker = read('website/player/sw.js','utf8').replace('__PLAYER_VERSION__',version);
write('dist/player/sw.js',worker);
write('dist/SHA256SUMS.txt',hash+'  '+apk+'\n');
write('dist/.nojekyll','');
write('dist/robots.txt','User-agent: *\nAllow: /\nSitemap: '+home+'/sitemap.xml\n');
write('dist/sitemap.xml','<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9"><url><loc>'+home+'/</loc></url><url><loc>'+home+'/player/</loc></url><url><loc>'+home+'/privacy/</loc></url></urlset>\n');
if (bundle) copy(source, 'dist/'+apk);
console.log('Built the landing page and local player in',output);
