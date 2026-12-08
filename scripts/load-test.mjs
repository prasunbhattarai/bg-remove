// Load test for the image pipeline server. Node 18+ (uses built-in fetch/FormData), no dependencies.
//
//   node scripts/load-test.mjs <imageDir> [--concurrency=2] [--url=http://localhost:8090/api/images]
//                              [--upscale=lanczos] [--factor=2] [--repeat=1]
//
// Uploads every .jpg/.png/.webp in <imageDir> (multipart, like the web page) with N requests in flight,
// and prints throughput, latency percentiles, errors and - on Windows - the server process's peak memory.
import fs from 'fs';
import path from 'path';
import { execFileSync } from 'child_process';

const args = Object.fromEntries(process.argv.slice(3).map(a => a.replace(/^--/, '').split('=')));
const dir = process.argv[2];
if (!dir) { console.error('usage: node scripts/load-test.mjs <imageDir> [--concurrency=2] ...'); process.exit(2); }
const url = args.url ?? 'http://localhost:8090/api/images';
const concurrency = +(args.concurrency ?? 2);
const repeat = +(args.repeat ?? 1);
const query = new URLSearchParams({ upscale: args.upscale ?? 'lanczos', factor: args.factor ?? '2' });
const files = fs.readdirSync(dir).filter(f => /\.(jpe?g|png|webp)$/i.test(f)).sort();
const jobs = Array.from({ length: repeat }, () => files).flat();
const port = new URL(url).port || '80';

// --- server memory sampling (Windows: working set + private bytes of the process listening on the port) ---
let serverPid = null, peakWs = 0, peakPrivate = 0, samples = 0;
function sampleMemory() {
  if (process.platform !== 'win32') return;
  try {
    const ps = 'param($p,$id) if (-not $id) { $id = (Get-NetTCPConnection -LocalPort $p -State Listen).OwningProcess }; ' +
      '$x = Get-Process -Id $id; "$id $($x.WorkingSet64) $($x.PrivateMemorySize64)"';
    const out = execFileSync('powershell', ['-NoProfile', '-Command', `& {${ps}} ${port} ${serverPid ?? ''}`],
      { encoding: 'utf8', timeout: 5000 }).trim().split(/\s+/);
    serverPid = out[0];
    peakWs = Math.max(peakWs, +out[1]);
    peakPrivate = Math.max(peakPrivate, +out[2]);
    samples++;
  } catch { /* sampling is best effort */ }
}
sampleMemory();
const baselineWs = peakWs;
const sampler = setInterval(sampleMemory, 1000);

// --- run ---
const results = [];
let next = 0;
const started = performance.now();
async function worker() {
  while (next < jobs.length) {
    const file = jobs[next++];
    const bytes = fs.readFileSync(path.join(dir, file));
    const form = new FormData();
    form.append('file', new Blob([bytes]), file);
    const t0 = performance.now();
    let status = 0, error = '', outSize = '', outBytes = 0;
    try {
      const res = await fetch(`${url}?${query}`, { method: 'POST', body: form });
      status = res.status;
      const body = Buffer.from(await res.arrayBuffer());
      outBytes = body.length;
      if (res.ok) outSize = res.headers.get('x-image-size') ?? '';
      else { try { error = JSON.parse(body.toString()).error; } catch { error = body.toString().slice(0, 80); } }
    } catch (e) {
      error = 'NETWORK: ' + (e.cause?.code ?? e.message);
    }
    const ms = performance.now() - t0;
    results.push({ file, inMB: bytes.length / 1048576, status, ms, error, outSize, outMB: outBytes / 1048576 });
    console.log(`${String(results.length).padStart(3)}/${jobs.length} ${status || 'ERR'} ${(ms / 1000).toFixed(1).padStart(5)}s `
      + `${(bytes.length / 1048576).toFixed(1).padStart(5)} MB -> ${outSize || error}  ${file}`);
  }
}
await Promise.all(Array.from({ length: concurrency }, worker));
const wall = (performance.now() - started) / 1000;
clearInterval(sampler);
sampleMemory();

// --- report ---
const ok = results.filter(r => r.status === 200);
const lat = ok.map(r => r.ms).sort((a, b) => a - b);
const pct = p => lat.length ? (lat[Math.min(lat.length - 1, Math.floor(p / 100 * lat.length))] / 1000).toFixed(1) + 's' : '-';
const errors = {};
results.filter(r => r.status !== 200).forEach(r => { const k = `${r.status || 'NET'} ${r.error}`; errors[k] = (errors[k] ?? 0) + 1; });
const inMB = results.reduce((s, r) => s + r.inMB, 0), outMB = ok.reduce((s, r) => s + r.outMB, 0);
console.log(`
== Load test: ${jobs.length} uploads, concurrency ${concurrency}, upscale ${query.get('upscale')} x${query.get('factor')}
succeeded      ${ok.length} / ${results.length}
wall time      ${wall.toFixed(1)} s   throughput ${(ok.length / wall * 60).toFixed(1)} images/min
latency        p50 ${pct(50)}  p90 ${pct(90)}  p99 ${pct(99)}  max ${pct(100)}
data           ${inMB.toFixed(0)} MB uploaded, ${outMB.toFixed(0)} MB PNG returned
errors         ${Object.keys(errors).length ? JSON.stringify(errors) : 'none'}`);
if (samples) console.log(`server memory  peak working set ${(peakWs / 1048576).toFixed(0)} MB (idle ${(baselineWs / 1048576).toFixed(0)} MB), `
  + `peak private ${(peakPrivate / 1048576).toFixed(0)} MB  [pid ${serverPid}, ${samples} samples]`);
