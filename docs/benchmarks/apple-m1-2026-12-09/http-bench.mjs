import { Agent, request } from 'node:http';
import { performance } from 'node:perf_hooks';
import { setTimeout as delay } from 'node:timers/promises';

const base = `http://127.0.0.1:${process.argv[2]}`;
const agent = new Agent({ keepAlive: true, maxSockets: 256 });
let id = 0;

function call(path, method, payload) {
  return new Promise((resolve, reject) => {
    const body = payload ? JSON.stringify(payload) : '';
    const req = request(base + path, {
      method, agent,
      headers: body ? { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(body) } : {},
    }, response => {
      let content = '';
      response.setEncoding('utf8');
      response.on('data', chunk => { content += chunk; });
      response.on('error', reject);
      response.on('end', () => {
        try { resolve({ status: response.statusCode, body: JSON.parse(content) }); }
        catch (error) { reject(error); }
      });
    });
    req.on('error', reject);
    req.setTimeout(8000, () => req.destroy(new Error('HTTP client timeout')));
    req.end(body);
  });
}

function percentiles(samples) {
  samples.sort((a, b) => a - b);
  return Object.fromEntries([50, 95, 99, 99.9].map(p => [p, +(samples[Math.ceil(samples.length * p / 100) - 1] ?? 0).toFixed(3)]));
}

async function run(rate, seconds) {
  const total = rate * seconds;
  const start = performance.now();
  const pending = new Set();
  const outcomes = {};
  const rtt = [], scheduled = [];
  let acknowledgedWithinWindow = 0;
  let droppedByClient = 0;
  let printedError = false;

  for (let sent = 0; sent < total;) {
    const due = start + sent * 1000 / rate;
    if (due > performance.now()) {
      await delay(Math.max(1, Math.floor(due - performance.now())));
      continue;
    }
    sent++;
    if (pending.size === 256) {
      droppedByClient++;
      continue;
    }
    const sequence = id++;
    const sell = sequence % 2 === 0;
    const pair = Math.floor(sequence / 2) % 10;
    const account = `S${String(1 + pair + (sell ? 0 : 10)).padStart(2, '0')}`;
    const order = {clientId: account, side: sell ? 'SELL' : 'BUY', price: 10000, quantity: 1,
      clientOrderId: `http-bench-${sequence}`};
    const dispatched = performance.now();
    const active = call('/api/orders', 'POST', order).then(({status, body}) => {
      const complete = performance.now();
      const key = `${status} ${body.outcome || 'UNKNOWN'}`;
      outcomes[key] = (outcomes[key] || 0) + 1;
      if (body.outcome === 'SUCCESS') {
        rtt.push(complete - dispatched);
        scheduled.push(complete - due);
        if (complete - start <= seconds * 1000) acknowledgedWithinWindow++;
      }
    }).catch(error => {
      outcomes.clientError = (outcomes.clientError || 0) + 1;
      if (!printedError) { console.error(error); printedError = true; }
    }).finally(() => pending.delete(active));
    pending.add(active);
  }
  await Promise.all(pending);
  return {rate, seconds, total, outcomes, droppedByClient, acknowledgedWithinWindow,
    successfulPerSecond: acknowledgedWithinWindow / seconds, successfulRttMs: percentiles(rtt),
    successfulScheduledToAckMs: percentiles(scheduled)};
}

try {
  const healthy = await call('/actuator/health', 'GET');
  if (healthy.body.status !== 'UP') throw new Error('Service is not healthy');
  console.log(JSON.stringify({warmup: await run(600, 5)}));
  await delay(1000);
  console.log(JSON.stringify(await run(800, 10)));
  await delay(1000);
  console.log(JSON.stringify(await run(2000, 10)));
  const { body } = await call('/api/recon/run', 'POST');
  console.log(JSON.stringify({reconciliationAnomalies: body.report.anomalies.length}));
} finally {
  agent.destroy();
}
