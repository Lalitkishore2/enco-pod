
'use strict';
const bands = [31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
const presets = {
  Flat:     [ 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
  Cinema:   [ 3, 3, 2, 1, 0,-1, 1, 2, 1, 2],
  Dialogue: [-4,-3,-2,-1, 0, 2, 3, 2, 0,-1],
  'Deep bass':[4,4, 3, 2, 1, 0, 0,-1, 0, 1],
  Warm:     [ 2, 3, 3, 2, 0, 0,-1,-1,-2,-2],
  Voices:   [-2,-2,-1, 0, 1, 3, 4, 2, 0,-1],
  Bright:   [-1,-1, 0, 0, 0, 1, 1, 2, 3, 2],
  Dynamic:  [ 3, 3, 2, 0,-1,-1, 0, 2, 2, 2],
  Soft:     [ 0, 1, 1, 1, 0, 0,-1,-2,-3,-3],
  Acoustic: [-1, 0, 1, 1, 0, 1, 2, 1, 1, 0]
};
const easyBands = [
  ['Bass', [0,1,2,3]], ['Voices', [4,5,6]], ['Treble', [7,8,9]]
];
const limit = n => Math.max(-6, Math.min(6, n));
const validCurve = g => Array.isArray(g) && g.length === bands.length &&
  bands.every((_,i) => Number.isInteger(g[i]) && g[i] === limit(g[i]));
const same = (a, b) => a.every((n,i) => n === b[i]);
const mean = (g, indexes) => Math.round(indexes.reduce((n,i) => n + g[i], 0) / indexes.length) || 0;
const hz = n => n < 1000 ? String(n) : n/1000 + 'k';
const db = n => (n > 0 ? '+' : '') + n + ' dB';
function adjust(base, indexes, target) {
  const change = limit(target) - mean(base, indexes);
  const next = base.slice();
  if (change === 0) return next;
  for (const i of indexes) next[i] = limit(base[i] + change);
  let left = limit(target) * indexes.length - indexes.reduce((n,i) => n + next[i], 0);
  while (left !== 0) {
    for (const i of indexes) {
      const step = Math.sign(left);
      if (Math.abs(next[i] + step) <= 6) {
        next[i] += step;
        left -= step;
      }
    }
  }
  return next;
}

const key = 'encopod.web.1';
function validName(name) {
  return typeof name === 'string' && name.trim().length > 0 && name.length <= 32 &&
    !Object.keys(presets).concat('Custom').some(x => name.toLowerCase() === x.toLowerCase());
}

// EP1 uses one base-13 digit per band. The weighted check digit catches typing errors.
function shareable(name) {
  return typeof name === 'string' && name.length > 0 && name.length <= 32 && name === name.trim() &&
    !/[\u0000-\u001f\u007f-\u009f\ud800-\udfff\u202a-\u202e\u2066-\u2069]/u.test(name);
}
function encodeProfile(gains, name) {
  if (!validCurve(gains)) throw Error('Invalid EQ gains');
  const digits = gains.map(v=>v+6);
  const check = digits.reduce((sum,n,i)=>sum + n*(i+1),0) % 13;
  const digit = n => '0123456789ABC'[n];
  const code = 'EP1-' + digits.map(digit).join('') + '-' + digit(check);
  if (!shareable(name)) return code;
  const encoded = btoa(String.fromCharCode(...new TextEncoder().encode(name)));
  return code + '.' + encoded.replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');
}
function decodeProfile(input) {
  if (typeof input !== 'string' || input.length > 256) return null;
  const text = input.trim();
  const parts = /^EP1-([0-9ABC]{10})-[0-9ABC](?:\.([a-zA-Z0-9_-]{1,128}))?$/.exec(text);
  if (!parts) return null;
  const gains = Array.from(parts[1], c => parseInt(c,13) - 6);
  let name;
  if (parts[2]) {
    try {
      const bytes = atob(parts[2].replace(/-/g,'+').replace(/_/g,'/'));
      name = new TextDecoder('utf-8',{fatal:true,ignoreBOM:true}).decode(Uint8Array.from(bytes,c=>c.charCodeAt(0)));
    } catch { return null; }
  }
  if (encodeProfile(gains,name) !== text) return null;
  return {name:name || 'Shared EQ',gains};
}
function qrImage(text) {
  return EQCodec.encodeQR(text,'data-url',{ecc:'medium',border:4,scale:8});
}
function readQR(pixels) {
  return EQCodec.decodeQR(pixels,{timeLimit:120});
}
async function readImage(file) {
  if (!file.size || file.size > 16*1024*1024 || !/^image\/(jpeg|jpg|png|webp|heic|heif)$/i.test(file.type)) {
    throw Error('Choose a JPEG, PNG, WebP or HEIC image under 16 MB.');
  }
  const link = URL.createObjectURL(file);
  try {
    const image = new Image();
    await new Promise((resolve,reject) => {
      image.onload = resolve;
      image.onerror = reject;
      image.src = link;
    });
    const w = image.naturalWidth, h = image.naturalHeight;
    if (!w || !h || w*h > 50000000) throw Error();
    const scale = Math.min(1,1440/Math.max(w,h));
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(w*scale);
    canvas.height = Math.round(h*scale);
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = '#fff';
    ctx.fillRect(0,0,canvas.width,canvas.height);
    ctx.drawImage(image,0,0,canvas.width,canvas.height);
    return readQR(ctx.getImageData(0,0,canvas.width,canvas.height));
  } catch {
    throw Error('Couldn’t read a QR. Try a closer photo, a cropped screenshot or the short code.');
  } finally { URL.revokeObjectURL(link); }
}
function mixSettings(value) {
  const setting = (v,min,fallback) => Number.isInteger(v) && v>=min && v<=100 ? v : fallback;
  return {volume:setting(value?.volume,0,100),balance:setting(value?.balance,-100,0),mono:value?.mono===true};
}
function setup(value) {
  return {
    A: validCurve(value?.A) ? value.A.slice() : presets.Cinema.slice(),
    B: validCurve(value?.B) ? value.B.slice() : presets.Dialogue.slice(),
    active: value?.active === 'B' ? 'B' : 'A', on:value?.on!==false, ...mixSettings(value)
  };
}
function restore(raw) {
  let saved;
  try { saved = JSON.parse(raw); } catch {}
  const profiles = [];
  if (Array.isArray(saved?.profiles)) {
    for (const p of saved.profiles) {
      if (profiles.length === 24) break;
      if (validName(p?.name) && validCurve(p.gains) && !profiles.some(x => x.name === p.name))
        profiles.push({name:p.name, gains:p.gains});
    }
  }
  const setups = [];
  if (Array.isArray(saved?.setups)) {
    for (const p of saved.setups) {
      if (setups.length===24) break;
      if (typeof p?.name==='string' && p.name.trim() && p.name.length<=32 &&
          validCurve(p.A) && validCurve(p.B) && !setups.some(x=>x.name===p.name))
        setups.push({name:p.name,...setup(p)});
    }
  }
  return {...setup(saved),fine:saved?.fine===true,profiles,setups};
}

function batteryPercent(value) {
  if (value?.byteLength!==1 || value.getUint8(0)>100) throw Error('Invalid battery level');
  return value.getUint8(0);
}

function findBuffer(ctx, side) {
  const rate = ctx.sampleRate, pulse = Math.floor(rate*.16);
  const buffer = ctx.createBuffer(2,6*rate,rate);
  const left = buffer.getChannelData(0), right = buffer.getChannelData(1);
  for (let second=0;second<6;second++) {
    for (const hz of [1040,1560]) {
      const start = second*rate + (hz===1040 ? 0 : Math.floor(rate/3));
      for (let i=0;i<pulse;i++) {
        const ramp = Math.min(1, i*60/rate, (pulse-1-i)*60/rate);
        const sample = Math.sin(2*Math.PI*hz*i/rate)*ramp*(1800+second*1100)/32768;
        if (side!=='right') left[start+i] = sample;
        if (side!=='left') right[start+i] = sample;
      }
    }
  }
  return buffer;
}

function clock(sec) {
  const n = Math.floor(Math.max(0, sec));
  const pad = s => String(s).padStart(2,'0');
  const hours = n >= 3600 ? Math.floor(n/3600) + ':' : '';
  const minutes = Math.floor(n/60) % 60;
  return hours + (hours ? pad(minutes) : minutes) + ':' + pad(n%60);
}

// A single MediaElementAudioSource streams the chosen file even for long tracks.
// Parallel analysis filters measure overlap without touching the audible graph.
function buildGraph(ctx, audio) {
  const input = ctx.createGain(), output = ctx.createGain();
  const probe = ctx.createBiquadFilter();
  probe.type = 'peaking';
  probe.Q.value = Math.SQRT2;
  const frequencies = new Float32Array([
    ...bands.filter(n => n < ctx.sampleRate / 2),
    ...Array.from({length:180}, (_,i) => 20 * (ctx.sampleRate / 40) ** (i / 180))
  ]);
  const magnitude = new Float32Array(frequencies.length), phase = new Float32Array(frequencies.length);
  const response = new Float32Array(frequencies.length);
  let tail = input;
  const filters = bands.map(hz => {
    if (hz >= ctx.sampleRate / 2) return null;
    const band = ctx.createBiquadFilter();
    band.type = 'peaking';
    band.frequency.value = hz;
    band.Q.value = probe.Q.value;
    band.gain.value = 0;
    tail.connect(band);
    tail = band;
    return band;
  });
  tail.connect(output);
  // Upmix mono sources to stereo before independently attenuating the two sides.
  input.channelCountMode = output.channelCountMode = 'explicit';
  output.channelCount = 2;
  const split = ctx.createChannelSplitter(2), stereo = ctx.createChannelMerger(2);
  output.connect(split);
  const channels = [0,1].map(i => {
    const gain = ctx.createGain();
    split.connect(gain,i);
    gain.connect(stereo,0,i);
    return gain;
  });
  stereo.connect(ctx.destination);
  let initialized = false;
  function mix({volume,balance,mono}) {
    input.channelCount = mono ? 1 : 2;
    channels.forEach((node,i) => {
      const scale = 1 - Math.max(0,i ? -balance : balance)/100;
      if (initialized) node.gain.setTargetAtTime(volume/100*scale,ctx.currentTime,.01);
      else node.gain.value = volume/100*scale;
    });
    initialized = true;
  }
  const source = ctx.createMediaElementSource(audio);
  source.connect(input);

  function apply(gains, enabled) {
    const target = enabled && validCurve(gains) ? gains : presets.Flat;
    response.fill(1);
    const now = ctx.currentTime;
    filters.forEach((band, i) => {
      if (band === null) return;
      band.gain.setTargetAtTime(target[i], now, .014);
      if (target[i] === 0) return;
      probe.frequency.value = bands[i];
      probe.gain.value = target[i];
      probe.getFrequencyResponse(frequencies, magnitude, phase);
      for (let p = 0; p < response.length; p++) response[p] *= magnitude[p];
    });
    const peak = Math.max(1, ...response);
    const trim = peak > 1 ? .95 / peak : 1;
    input.gain.setTargetAtTime(trim, now, trim < input.gain.value ? .004 : .032);
  }
  function schedule(seconds) {
    const now = ctx.currentTime;
    const param = output.gain;
    param.cancelScheduledValues(now);
    param.setValueAtTime(1,now);
    if (seconds > 0) {
      param.setValueAtTime(1, now + Math.max(0,seconds-1));
      param.linearRampToValueAtTime(0, now + seconds);
    }
  }
  return {ctx, source, filters, apply, schedule, mix};
}
