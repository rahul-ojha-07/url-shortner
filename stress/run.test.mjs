import test from 'node:test'
import assert from 'node:assert/strict'
import {createRun, target, validate} from './run.mjs'

const config = {accounts:2, links:3, visits:4, concurrency:3}

test('rejects invalid or excessive work', () => {
  for (const change of [{links:0},{visits:1.5},{accounts:501},{concurrency:101},{accounts:500,links:100},{links:100,visits:999}]) {
    assert.throws(() => validate({...config,...change}))
  }
})

test('each account owns its links and each redirect is checked without following it', async () => {
  const owners = new Map(), items = new Map()
  let active = 0, peak = 0
  const run = createRun(config, async (url,opts) => {
    active++
    peak = Math.max(active,peak)
    await new Promise(resolve => setImmediate(resolve))
    active--
    assert.equal(new URL(url).origin,target)
    assert.equal(opts.redirect,'manual')
    const path = new URL(url).pathname
    const auth = opts.headers.Authorization
    if (path.endsWith('/register')) {
      const token = 'private'+owners.size
      owners.set('Bearer '+token,0)
      return Response.json({token})
    }
    if (path.endsWith('/shorten')) {
      owners.set(auth,owners.get(auth)+1)
      const shortKey = 'key'+items.size
      items.set(shortKey,{auth,url:JSON.parse(opts.body).url,count:0})
      return Response.json({shortKey})
    }
    const shortKey = path.split('/').at(-1)
    const link = items.get(shortKey)
    if (path.includes('analytics')) {
      assert.equal(auth,link.auth)
      return Response.json({shortKey,destinationUrl:link.url,clickCount:link.count})
    }
    assert.equal(auth,undefined)
    link.count++
    return Response.redirect(link.url,302)
  })
  const result = await run.run()
  assert.equal(result.status,'Passed')
  assert.equal(peak,3)
  assert.deepEqual([...owners.values()],[3,3])
  assert.equal(result.verified,6)
  assert.equal(result.opened,24)
  assert.equal(result.recorded,24)
  assert.equal(result.requests,38)
  assert.ok(result.rows.every(row => row.rps > 0))
  assert.ok(result.series.every(b => b.second <= result.ms/1000))
  assert.ok(!JSON.stringify(result).includes('private'))
})

test('failed signups are counted and never create guest links',async () => {
  const result = await createRun(config, async () => new Response('',{status:429})).run()
  assert.equal(result.status,'Issues')
  assert.equal(result.failed,2)
  assert.equal(result.requests,2)
  assert.equal(result.rows[0].codes['429'],2)
})

test('stop cancels outstanding requests', async () => {
  const work = createRun(config, (_, {signal}) => new Promise((_,reject) =>
    signal.addEventListener('abort',()=>reject(signal.reason))))
  const running = work.run()
  work.stop()
  assert.equal((await running).status,'Stopped')
})
