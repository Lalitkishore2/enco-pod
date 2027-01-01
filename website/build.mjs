// From the repository root run "node website/build.mjs". No build dependencies.
import {copyFileSync as copy, cpSync, mkdirSync, readFileSync as read, writeFileSync as write} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {createHash} from 'node:crypto';
import {resolve} from 'node:path';
process.chdir(fileURLToPath(new URL('../', import.meta.url)));
const repo = 'https://github.com/Lalitkishore2/enco-pod';
const home = (process.env.SITE_URL || 'https://enco-pod.sams-foods-a-0485.chatgpt.site').replace(/\/$/,'');
if (!/^https:\/\/[a-z0-9.-]+(\/[a-z0-9_-]+)*$/i.test(home)) throw Error('Invalid site URL');
const output = resolve('dist');
const bundle = process.argv.includes('--bundle');
mkdirSync(output, {recursive:true});
const hash = 'b01474fea3b0845cc21d5613275d22e9e9fb6bc8305c09cf23571deb861e924b';
const apk = 'Enco-Pod.apk';
const fields = {
  HOME:home, SOURCE:repo,
  REPORT:repo + '/issues/new?template=device-report.yml',
  IOS:repo + '/tree/main/ios',
  WINDOWS:repo + '/tree/main/windows',
  APK:bundle ? apk : repo + '/releases/download/v0.1.6-beta/' + apk
};
for (const file of ['brand.svg','buds.webp','buds-small.webp','tuning.webp','transfer.webp','style.css','app.js','share.jpg']) {
  copy('website/'+file,'dist/'+file);
}
copy('android/app/src/main/res/font/manrope.ttf','dist/manrope.ttf');
copy('android/app/src/main/res/raw/manrope_license.txt','dist/manrope-license.txt');
cpSync('website/player','dist/player',{recursive:true});
const page = read('website/index.html','utf8').replace(/\{\{([A-Z_]+)\}\}/g, (_, key) => {
  if (!fields[key]) throw Error('Missing site field ' + key);
  return fields[key];
});
write('dist/index.html',page);
const player = read('web/index.html','utf8');
const core = player.match(/<script>([\s\S]*?)<\/script>/)?.[1];
if (!core?.includes('function buildGraph(') || !core.includes('function encodeProfile(')) throw Error('No EQ engine found');
write('dist/sound.js',core);
write('dist/player/index.html',player
  .replace('img-src blob:',"manifest-src 'self'; img-src 'self' blob:")
  .replace('<link rel="icon" href="data:,">', [
   '<link rel="icon" href="icon-192.png">',
   '<link rel="apple-touch-icon" href="icon-180.png">',
   '<link rel="manifest" href="app.webmanifest">',
   '<meta name="apple-mobile-web-app-title" content="Enco Pod">',
   '<meta name="mobile-web-app-capable" content="yes">'
  ].join('\n')));
write('dist/SHA256SUMS.txt',hash+'  '+apk+'\n');
write('dist/.nojekyll','');
write('dist/robots.txt','User-agent: *\nAllow: /\nSitemap: '+home+'/sitemap.xml\n');
write('dist/sitemap.xml','<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9"><url><loc>'+home+'/</loc></url><url><loc>'+home+'/player/</loc></url></urlset>\n');
if (bundle) {
  if (createHash('sha256').update(read('release/'+apk)).digest('hex') !== hash) throw Error('APK does not match release');
  copy('release/'+apk, 'dist/'+apk);
}
console.log('Built the landing page and local player in',output);
