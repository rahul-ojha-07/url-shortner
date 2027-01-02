import {randomUUID} from 'node:crypto'
import {setTimeout as sleep} from 'node:timers/promises'

export const target = 'http://backend:8080'
const stages = ['Register', 'Create', 'Redirect', 'Analytics']

export function validate(input) {
  const {accounts, links, visits, concurrency} = input ?? {}
  for (const [n, max] of [[accounts,500], [links,100], [visits,1000], [concurrency,100]]) {
    if (!Number.isInteger(n) || n < 1 || n > max) throw Error('Check the workload limits.')
  }
  if (accounts * links > 5000 || accounts * links * visits > 100000) {
    throw Error('Limit each run to 5,000 links and 100,000 visits.')
  }
  return {accounts, links, visits, concurrency}
}

function stats(times) {
  const sorted = [...times].sort((a,b) => a-b)
  const at = p => sorted[Math.ceil(p * sorted.length) - 1] ?? 0
  return {requests: times.length, p50: at(.5), p95: at(.95), p99: at(.99)}
}

export function createRun(input, request = fetch) {
  const config = validate(input)
  const {accounts, links, visits, concurrency} = config
  const id = randomUUID()
  const started = Date.now()
  const start = performance.now()
  const elapsed = () => performance.now() - start
  const total = accounts + accounts * links * (2 + visits)
  const report = {id, started, config, total, status:'Running', stage:'Register',
    done:0, registered:0, created:0, opened:0, recorded:0, verified:0, errors:{}}
  const abort = new AbortController()
  const {signal} = abort
  const data = stages.map(name => ({name, times:[], failed:0, codes:{}}))
  const series = []
  let stage = 0
  let final

  function snapshot() {
    if (final) return final
    const ms = Math.round(elapsed())
    const rows = data.map(({name,times,failed,codes,begin,end}) => {
      const duration = begin == null ? 0 : Math.max(1, Math.round((end ?? ms) - begin))
      return {name,failed,codes:{...codes},...stats(times),ms:duration,
        rps:duration ? Math.round(times.length*1000/duration) : 0}
    })
    const requests = rows.reduce((sum,r) => sum+r.requests,0)
    const failed = rows.reduce((sum,r) => sum+r.failed,0)
    return {...report, errors:{...report.errors}, ms, requests, failed, rows,
      rps: Math.round(requests * 1000 / Math.max(1, ms)),
      series:series.filter(Boolean).map(b => ({second:b.second, ...stats(b.times), failed:b.failed}))}
  }

  async function hit(path, {token, body, destination, check}) {
    const row = data[stage]
    const before = elapsed()
    let code = 'Network', error
    try {
      const response = await request(target + path, {
        method: body ? 'POST' : 'GET', redirect:'manual',
        signal:AbortSignal.any([signal, AbortSignal.timeout(10000)]),
        headers:{...(token && {Authorization:'Bearer '+token}), ...(body && {'Content-Type':'application/json'})},
        body:body && JSON.stringify(body)
      })
      code = String(response.status)
      const text = await response.text()
      if (response.status !== (destination ? 302 : 200)) error = 'HTTP '+code
      else if (destination) {
        if (response.headers.get('location') === destination) return true
        error = 'Wrong destination'
      } else {
        const value = JSON.parse(text)
        if (check(value)) return value
        error = 'Unexpected response'
      }
    } catch (e) {
      if (signal.aborted) throw signal.reason
      error = e.name === 'TimeoutError' ? 'Timeout' : code === 'Network' ? 'Connection failed' : 'Invalid response'
    } finally {
      if (!signal.aborted) {
        const end = elapsed()
        const second = Math.floor(end / 1000)
        const bucket = series[second] ??= {second, times:[], failed:0}
        const time = Math.round((end - before)*10)/10
        bucket.times.push(time)
        row.times.push(time)
        row.codes[code] = (row.codes[code] || 0)+1
        if (error) {
          row.failed++
          bucket.failed++
          const key = row.name+' · '+error
          report.errors[key] = (report.errors[key] || 0)+1
        }
      }
    }
  }

  async function batch(index, count, task) {
    stage = index
    report.stage = stages[index]
    data[index].begin ??= elapsed()
    data[index].end = undefined
    let next = 0
    async function worker() {
      while (next < count && !signal.aborted) {
        await task(next++)
        if (index !== 3) report.done++
      }
    }
    await Promise.all(Array.from({length:Math.min(concurrency,count)},worker))
    data[index].end = elapsed()
    signal.throwIfAborted()
  }

  async function run() {
    const tokens = []
    const items = []
    try {
      await batch(0, accounts, async i => {
        const user = await hit('/api/auth/register', {
          body:{username:'Load '+i,email:id+'-'+i+'@example.invalid',password:randomUUID()},
          check:v => typeof v.token === 'string' && v.token.length > 0
        })
        if (user) { tokens.push(user.token); report.registered++ }
      })
      await batch(1, tokens.length*links, async i => {
        const token = tokens[i % tokens.length]
        const url = 'https://example.invalid/'+id+'/'+i
        const link = await hit('/api/shorten', {token, body:{url},
          check:v => typeof v.shortKey === 'string' && /^[a-zA-Z0-9_-]{1,10}$/.test(v.shortKey)})
        if (link) {
          items.push({key:link.shortKey, url, token, clicks:0})
          report.created++
        }
      })
      await batch(2, items.length*visits, async i => {
        const item = items[i % items.length]
        if (await hit('/'+item.key, {destination:item.url})) {
          item.clicks++
          report.opened++
        }
      })
      // Retry in rounds so a missing click never blocks a worker from checking other links.
      let pending = items
      const waits = [0,500,1500,3000]
      for (const wait of waits) {
        if (!pending.length) break
        if (wait) await sleep(wait, undefined, {signal})
        const retry = []
        await batch(3, pending.length, async i => {
          const {key,token,url,clicks} = pending[i]
          const value = await hit('/api/analytics/'+key, {token, check:v =>
            v.shortKey === key && v.destinationUrl === url && Number.isSafeInteger(v.clickCount)})
          if (value && value.clickCount < clicks && wait !== waits.at(-1)) {
            retry.push(pending[i])
            return
          }
          report.done++
          if (value) {
            report.recorded += value.clickCount
            if (value.clickCount === clicks) report.verified++
            else report.errors['Analytics · Click mismatch'] = (report.errors['Analytics · Click mismatch'] || 0)+1
          }
        })
        pending = retry
      }
      report.status = Object.keys(report.errors).length ? 'Issues' : 'Passed'
    } catch {
      report.status = signal.aborted ? 'Stopped' : 'Failed'
    }
    final = snapshot()
    return final
  }
  return {run, snapshot, stop:() => abort.abort()}
}
