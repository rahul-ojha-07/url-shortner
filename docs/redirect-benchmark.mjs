// Run from the repository root against an isolated, idle Compose stack.
import { execFileSync } from 'node:child_process'
import { performance } from 'node:perf_hooks'

const base = 'http://localhost:8080'
const destination = 'https://example.org/benchmark'
const concurrency = 4
const requests = 2000

function counters() {
  const output = execFileSync('docker', [
    'compose', '-f', 'docker-compose.deploy.yml', 'exec', '-T', 'redis',
    'redis-cli', 'INFO', 'stats'
  ], { encoding: 'utf8' })
  const read = name => Number(output.match(new RegExp(name + ':(\\d+)'))[1])
  return { hits: read('keyspace_hits'), misses: read('keyspace_misses') }
}

const creation = await fetch(base + '/api/shorten', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ url: destination })
})
if (!creation.ok) throw Error('Shortening failed with HTTP ' + creation.status)
const { shortKey } = await creation.json()
async function redirect() {
  const response = await fetch(base + '/' + shortKey, {
    redirect: 'manual', signal: AbortSignal.timeout(5000)
  })
  await response.arrayBuffer()
  return response.status === 302 && response.headers.get('location') === destination
}

for (let i = 0; i < 100; i++) {
  if (!await redirect()) throw Error('Warmup failed')
}
const before = counters()
const times = []
let errors = 0
let next = 0
const start = performance.now()
await Promise.all(Array.from({ length: concurrency }, async () => {
  while (next++ < requests) {
    const t = performance.now()
    try {
      if (!await redirect()) errors++
    } catch {
      errors++
    }
    times.push(performance.now() - t)
  }
}))
const seconds = (performance.now() - start) / 1000
const after = counters()
times.sort((a, b) => a - b)
const percentile = p => times[Math.ceil(requests * p / 100) - 1]
const hits = after.hits - before.hits
const misses = after.misses - before.misses
console.log({ requests, concurrency, seconds, requestsPerSecond: requests / seconds,
  p50ms: percentile(50), p95ms: percentile(95), p99ms: percentile(99),
  errors, hits, misses, hitRatio: hits / (hits + misses) })
if (errors || hits + misses !== requests) process.exitCode = 1
