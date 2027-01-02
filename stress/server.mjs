import {createServer} from 'node:http'
import {readFileSync, writeFileSync, renameSync, existsSync} from 'node:fs'
import {createRun, target} from './run.mjs'

const file = '/reports/runs.json'
const history = existsSync(file) ? JSON.parse(readFileSync(file,'utf8')) : []
let active, ready = false
async function probe() {
  if (active) return
  try {
    const res = await fetch(target+'/api/my-urls', {redirect:'manual', signal:AbortSignal.timeout(2000)})
    await res.body?.cancel()
    ready = res.status === 401
  } catch { ready = false }
}
probe()
setInterval(probe, 3000)

const assets = new Map([['/',['index.html','text/html']], ['/app.js',['app.js','text/javascript']], ['/style.css',['style.css','text/css']]])
createServer(async (req,res) => {
  const send = (status, value) => {
    res.writeHead(status, {'Content-Type':'application/json'})
    res.end(JSON.stringify(value))
  }
  res.setHeader('Cache-Control','no-store')
  res.setHeader('Content-Security-Policy',"default-src 'self'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'")
  const host = req.headers.host
  if (!['localhost:9091','127.0.0.1:9091'].includes(host)) return send(403,'Local access only')
  try {
    if (req.method === 'GET') {
      if (assets.has(req.url)) {
        const [name,type] = assets.get(req.url)
        const content = readFileSync(name)
        res.writeHead(200, {'Content-Type':type+'; charset=utf-8'})
        return res.end(content)
      }
      if (req.url === '/state') return send(200, {
        ready, current:active?.snapshot() ?? history[0],
        history:history.map(({id,started,status,config}) => ({id,started,status,config}))
      })
      const saved = history.find(r => req.url === '/report/'+r.id)
      if (saved) return send(200,saved)
    }
    if (req.method === 'POST') {
      if (req.headers.origin !== 'http://'+host || req.headers['content-type'] !== 'application/json') return send(403,'Invalid origin')
      if (req.url === '/stop') {
        active?.stop()
        return send(200,'Stopping')
      }
      if (req.url === '/start') {
        let body = ''
        for await (const chunk of req) {
          body += chunk
          if (body.length > 1024) return send(413,'Invalid workload')
        }
        if (active || !ready) return send(409,'Backend unavailable or run in progress.')
        active = createRun(JSON.parse(body))
        const initial = active.snapshot()
        active.run().then(report => {
          active = undefined
          history.unshift(report)
          history.splice(20)
          writeFileSync(file+'.tmp', JSON.stringify(history))
          renameSync(file+'.tmp', file)
        }).catch(() => console.error('Could not persist run history'))
        return send(202,initial)
      }
    }
    send(404,'Not found')
  } catch (e) { send(400,e.message) }
}).listen(9091,'0.0.0.0')
