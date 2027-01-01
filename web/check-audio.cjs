// Optional offline quality check. Requires node-web-audio-api 2.3.0 for Node, never a page dependency.
const {OfflineAudioContext} = require('node-web-audio-api');
const test = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const vm = require('node:vm');
const page = readFileSync(require('node:path').join(__dirname,'index.html'), 'utf8');
const code = page.split('<script>')[1].split('</script>')[0];
const {buildGraph, presets} = vm.runInNewContext(code + '\n({buildGraph, presets})', {Float32Array});

async function measure(rate, profile, enabled=true) {
  const context = new OfflineAudioContext(1, rate, rate);
  // A synthetic two-tone buffer substitutes for the browser's media element.
  const source = context.createBufferSource();
  const buffer = context.createBuffer(1, rate, rate);
  const input = buffer.getChannelData(0);
  for (let i=0; i<rate; i++) {
    input[i] = .1 * (Math.sin(2*Math.PI*63*i/rate) + Math.sin(2*Math.PI*2000*i/rate));
  }
  source.buffer = buffer;
  const graph = buildGraph({
    sampleRate:rate, currentTime:0, destination:context.destination,
    createGain:() => context.createGain(), createBiquadFilter:() => context.createBiquadFilter(),
    createMediaElementSource:() => source
  }, null);
  graph.apply(presets[profile], enabled);
  source.start(0);
  const result = (await context.startRendering()).getChannelData(0);
  assert.ok(result.every(n=>Number.isFinite(n) && Math.abs(n)<.5));
  function level(hz){
    let s=0,c=0;
    for(let i=rate/2;i<rate;i++){
      const phase=2*Math.PI*hz*i/rate;
      s+=result[i]*Math.sin(phase);c+=result[i]*Math.cos(phase);
    }
    return 20*Math.log10(4*Math.hypot(s,c)/rate/.1);
  }
  return level(63)-level(2000);
}

for(const rate of [44100,48000]){
  test('Bass vs. voice and bypass at '+rate+' Hz',async()=>{
    const bass=await measure(rate,'Deep bass');
    const voice=await measure(rate,'Dialogue');
    const bypass=await measure(rate,'Deep bass',false);
    console.log('Bass / voice / bypass relative dB',...[bass,voice,bypass].map(v=>v.toFixed(2)));
    assert.ok(bass>2.5 && voice < -4 && bass-voice>8);
    assert.ok(Math.abs(bypass)<.05);
  });
}
