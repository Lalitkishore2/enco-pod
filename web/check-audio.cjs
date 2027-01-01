// Optional offline quality check. Requires node-web-audio-api 2.3.0 for Node, never a page dependency.
const {OfflineAudioContext} = require('node-web-audio-api');
const test = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const vm = require('node:vm');
const page = readFileSync(require('node:path').join(__dirname,'index.html'), 'utf8');
const code = page.split('<script>')[1].split('</script>')[0];
const {buildGraph, presets, bands} = vm.runInNewContext(code + '\n({buildGraph, presets, bands})', {Float32Array});

// Use a real Web Audio graph with a synthetic buffer in place of a media element.
// Allow half a second for the filters to settle after each change, then measure one second.
async function renderSequence(rate, channels, steps, outputs=channels.length) {
  const segment = rate * 1.5;
  const length = segment * steps.length;
  const context = new OfflineAudioContext(outputs, length, rate);
  const source = context.createBufferSource();
  const buffer = context.createBuffer(channels.length, length, rate);
  channels.forEach((tones, ch) => {
    const input = buffer.getChannelData(ch);
    for (const [hz, amplitude] of tones) {
      for (let i=0; i<length; i++) input[i] += amplitude * Math.sin(2*Math.PI*hz*i/rate);
    }
  });
  source.buffer = buffer;
  // Queue automation on one graph before rendering. Offline suspend/resume
  // can race the renderer on a busy host. We measure only settled responses.
  const clock = {
    sampleRate:rate, currentTime:0, destination:context.destination,
    createGain:() => context.createGain(), createBiquadFilter:() => context.createBiquadFilter(),
    createChannelSplitter:n=>context.createChannelSplitter(n),createChannelMerger:n=>context.createChannelMerger(n),
    createMediaElementSource:() => source
  };
  const graph = buildGraph(clock, null);
  steps.forEach((step,i) => {
    clock.currentTime = i*segment/rate;
    graph.apply(step[0], step[1]);
    if (step[2]) graph.mix(step[2]);
  });
  source.start(0);
  const result = await context.startRendering();
  const output = Array.from({length:outputs}, (_, ch) => {
    const samples = result.getChannelData(ch);
    assert.ok(samples.every(n => Number.isFinite(n) && Math.abs(n)<.5));
    return samples;
  });
  return steps.map((_,i) => {
    const end = (i+1)*segment;
    return output.map(samples => samples.subarray(end-rate,end));
  });
}

async function render(rate, channels, curve, enabled=true, outputs=channels.length) {
  return (await renderSequence(rate,channels,[[curve,enabled]],outputs))[0];
}

// Goertzel projection for an integer-Hz tone in one second of samples.
function amplitude(samples, hz) {
  const coeff = 2*Math.cos(2*Math.PI*hz/samples.length);
  let a=0,b=0;
  for (const sample of samples) {
    const next = sample + coeff*a - b;
    b=a; a=next;
  }
  return 2*Math.sqrt(a*a + b*b - coeff*a*b)/samples.length;
}

function relativeDb(samples) {
  return 20*Math.log10(amplitude(samples,63)/amplitude(samples,2000));
}

const pair = [[63,.08],[2000,.08]];
for(const rate of [44100,48000]){
  test('Bass vs. voice and bypass at '+rate+' Hz',async()=>{
    const bass=relativeDb((await render(rate,[pair],presets['Deep bass']))[0]);
    const voice=relativeDb((await render(rate,[pair],presets.Dialogue))[0]);
    const bypass=relativeDb((await render(rate,[pair],presets['Deep bass'],false))[0]);
    console.log('Bass / voice / bypass relative dB',...[bass,voice,bypass].map(v=>v.toFixed(2)));
    assert.ok(bass>2.5 && voice < -4 && bass-voice>8);
    assert.ok(Math.abs(bypass)<.05);
  });
}

for (const rate of [8000,16000,32000,44100,48000,96000]) {
  test('Mono speaker response for every preset at '+rate+' Hz', async () => {
    const tones = bands.filter(hz => hz<rate/2).map(hz => [hz,.02]);
    const signatures = new Set();
    for (const [name,curve] of Object.entries(presets)) {
      const [samples] = await render(rate,[tones],curve);
      const response = tones.map(([hz,input]) => {
        const gain = amplitude(samples,hz)/input;
        assert.ok(gain>.1 && gain<1.005, name+' at '+hz+' Hz, gain '+gain);
        if (name==='Flat') assert.ok(Math.abs(gain-1)<.001);
        return gain.toFixed(2);
      });
      signatures.add(response.join(','));
    }
    assert.equal(signatures.size,10,'All ten presets should sound distinct at this rate');
    if (rate<=32000) {
      const unsupported = bands.map(hz => hz>=rate/2 ? 6 : 0);
      const [samples] = await render(rate,[tones],unsupported);
      for (const [hz,input] of tones) assert.ok(Math.abs(amplitude(samples,hz)/input-1)<.001);
    }
  });
}

test('Custom EQ preserves asymmetric stereo and survives a mono speaker downmix', async () => {
  const stereo = [pair, [[125,.02],[1000,.02]]];
  const boost = [0,6,0,0,0,0,-6,0,0,0];
  const reversed = boost.map(n=>-n);
  const [[left,right],[cut],bypass] = await renderSequence(48000,stereo,[
    [boost,true], [reversed,true], [reversed,false]
  ]);
  assert.ok(relativeDb(left)>11);
  assert.ok(amplitude(right,125)>.005 && amplitude(right,1000)>.005);
  for (const [hz] of stereo[0]) assert.ok(amplitude(right,hz)<1e-5);
  for (const [hz] of stereo[1]) assert.ok(amplitude(left,hz)<1e-5);
  const [mono] = await render(48000,stereo,boost,true,1);
  assert.ok(mono.every((sample,i) => Math.abs(sample-(left[i]+right[i])/2)<1e-5));
  assert.ok(relativeDb(cut)<-11);
  stereo.forEach((tones,ch) => {
    for (const [hz,input] of tones) assert.ok(Math.abs(amplitude(bypass[ch],hz)-input)<1e-5);
  });
});

test('browser balance attenuates one channel, volume limits both and mono sums without boosting', async () => {
  const stereo = [[[500,.04]],[[1000,.02]]];
  const [[l,r]] = await renderSequence(48000,stereo,[[presets.Flat,true,{balance:75,volume:40,mono:false}]]);
  assert.ok(Math.abs(amplitude(l,500)-.004)<.0001 && amplitude(l,1000)<.00001);
  assert.ok(Math.abs(amplitude(r,1000)-.008)<.0001 && amplitude(r,500)<.00001);
  const [both] = await renderSequence(48000,stereo,[[presets.Flat,false,{balance:0,volume:100,mono:true}]]);
  for(const ch of both) {
    assert.ok(Math.abs(amplitude(ch,500)-.02)<.0001 && Math.abs(amplitude(ch,1000)-.01)<.0001);
  }
});

test('Invalid or incomplete custom gains leave all bands unmodified', async () => {
  for (const curve of [[0,7,...Array(8).fill(0)], [0,6], Array(10), [0,NaN,...Array(8).fill(0)], null]) {
    const [samples] = await render(48000,[pair],curve);
    for (const [hz,input] of pair) assert.ok(Math.abs(amplitude(samples,hz)-input)<1e-5);
  }
});
