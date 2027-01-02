const $ = s => document.querySelector(s)
const fmt = n => n.toLocaleString('en-US')
const inputs = [...document.querySelectorAll('input')]
const presets = [[2,2,3,2],[10,10,20,10],[50,20,50,40]]
const buttons = [...document.querySelectorAll('.presets button')]
const config = () => Object.fromEntries(inputs.map(i => [i.id,i.valueAsNumber]))
let current, selected, ready, pending = false

function update(){
  const {accounts,links,visits} = config()
  const count = accounts*links
  const busy = current?.status === 'Running'
  const valid = inputs.every(i => i.validity.valid) && count <= 5000 && count*visits <= 100000
  $('#estimate').textContent = valid ? fmt(count)+' links  ·  '+fmt(count*visits)+' visits' :
    'Use whole numbers within the field limits. Maximum 5,000 links and 100,000 visits.'
  $('#start').disabled = !valid || !ready || pending
  $('#start').hidden = busy
  $('#stop').hidden = !busy
  $('#history').disabled = busy || pending
  for (const input of inputs) input.disabled = busy
  buttons.forEach((b,i) => {
    b.disabled = busy
    b.classList.toggle('active', inputs.every((input,j) => input.valueAsNumber === presets[i][j]))
  })
}
buttons.forEach((b,i) => b.onclick = () => {
  inputs.forEach((input,j) => input.value = presets[i][j])
  update()
})
$('#work').oninput = update

function plot(el, run, key, color){
  if (!run?.series.length) {el.textContent = 'Waiting for requests'; return}
  const seconds = Math.max(1, Math.ceil(run.ms/1000), run.series.at(-1).second+1)
  const step = Math.ceil(seconds/50)
  const size = Math.ceil(seconds/step)
  const values = Array(size).fill(0)
  for (const s of run.series) {
    const i = Math.floor(s.second/step)
    values[i] = key === 'requests' ? values[i]+s.requests : Math.max(values[i],s.p95)
  }
  if (key === 'requests') values.forEach((v,i) => values[i] = Math.round(v/Math.min(step,seconds-i*step)))
  const max = Math.max(2, Math.ceil(Math.max(...values)/2)*2)
  const width = 320/size
  let html = ''
  for (const n of [0,1,2]){
    const y = 130-58*n
    html += `<path d="M48 ${y}h320" stroke="#e6eaf0"/><text x="40" y="${y+4}" text-anchor="end">${fmt(max*n/2)}</text>`
  }
  const points = []
  values.forEach((v,i) => {
    const x = 48+width*(i+.5), y = 130-116*v/max
    const title = `<title>${i*step}–${Math.min(seconds,(i+1)*step)} s · ${v} ${key==='requests'?'req/s':'ms p95'}</title>`
    if (key==='requests') {
      const w = Math.min(54,width*.72)
      html += `<rect x="${x-w/2}" y="${y}" width="${w}" height="${130-y}" rx="2" fill="${color}">${title}</rect>`
    } else {
      points.push(x+','+y)
      html += `<circle cx="${x}" cy="${y}" r="3.6" fill="${color}">${title}</circle>`
    }
  })
  if (points.length) html += `<polyline points="${points.join(' ')}" fill="none" stroke="${color}" stroke-width="2.5" pointer-events="none"/>`
  el.innerHTML = `<svg viewBox="0 0 380 160" fill="#697587" font-size="11">${html}<text x="48" y="151">0 s</text><text x="368" y="151" text-anchor="end">${seconds} s</text></svg>`
}

function draw(r){
  $('#export').disabled = !r || r.status === 'Running'
  $('#status').textContent = $('#status').className = r?.status || 'Ready'
  $('#duration').textContent = ((r?.ms||0)/1000).toFixed(1)+' s'
  if (r) {
    const c = r.config
    $('#summary').textContent = (r.status==='Running'?r.stage+' · ':'')+
      c.accounts+' accounts × '+c.links+' links × '+c.visits+' visits · '+c.concurrency+' concurrent'
    $('progress').value = r.done/r.total
  }
  const rows = r?.rows || []
  const metrics = [['Requests',r?.requests],['Avg req/s',r?.rps],['Redirect p95',rows[2]?.requests ? rows[2].p95 : null,' ms'],['Failed requests',r?.failed]]
  $('#metrics').innerHTML = metrics.map(([name,n,unit]) =>
    `<div><small>${name}</small><b>${n==null?'—':fmt(n)+(unit||'')}</b></div>`).join('')
  plot($('#traffic'),r,'requests','#6152da')
  plot($('#latency'),r,'p95','#009880')
  $('tbody').innerHTML = rows.map(row => `<tr><td>${row.name}</td><td>${fmt(row.requests)}</td><td>${row.requests && row.rps != null ? fmt(row.rps) : '—'}</td>
    <td class="${row.failed?'bad':''}">${fmt(row.failed)}</td>${['p50','p95','p99'].map(k => '<td>'+(row.requests?row[k]+' ms':'—')+'</td>').join('')}</tr>`).join('')
  const checks = $('#checks')
  checks.textContent = 'No requests yet.'
  if (r) {
    checks.textContent = `${r.registered} registered · ${fmt(r.created)} links · ${fmt(r.opened)} valid redirects · `
    if (r.stage !== 'Analytics') {
      checks.textContent += r.status === 'Running' ? 'Click verification pending' : 'Clicks not checked'
    } else {
      checks.textContent += `${fmt(r.recorded)} recorded clicks · ${fmt(r.verified)}/${fmt(r.created)} links verified`
    }
  }
  const errors = Object.entries(r?.errors||{}).map(([key,n])=>key+' × '+n)
  if (r?.status === 'Issues' && r.recorded < r.opened) errors.push(fmt(r.opened-r.recorded)+' unconfirmed clicks')
  $('#errors').textContent = errors.join('  /  ')
}

async function api(url,body){
  const res = await fetch(url,body ? {method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)} : {})
  const value = await res.json()
  if (!res.ok) throw Error(value)
  return value
}
async function poll(){
  try {
    const state = await api('/state')
    ready = state.ready
    current = state.current
    if (current?.status === 'Running') selected = null
    const list = $('#history')
    if (list.dataset.latest !== (state.history[0]?.id || '-') || !selected && list.value) {
      list.dataset.latest = state.history[0]?.id || '-'
      list.replaceChildren(new Option('Latest run',''),...state.history.map(r =>
        new Option(new Date(r.started).toLocaleString()+' · '+r.status,r.id)))
      list.value = selected?.id || ''
    }
    if (!selected) draw(current)
    $('#health').textContent = ready ? 'Test stack online' : 'Waiting for backend'
  } catch {
    ready = false
    $('#health').textContent = 'Dashboard disconnected'
  }
  $('#health').classList.toggle('ok',ready)
  update()
  setTimeout(poll,current?.status==='Running'?500:1000)
}
$('#history').onchange = async e => {
  try {
    const id = e.target.value
    selected = id ? await api('/report/'+id) : null
    draw(selected || current)
  } catch (err) {$('#message').textContent=err.message}
}
async function action(path){
  pending = true
  update()
  $('#message').textContent = ''
  try {
    const result = await api(path,config())
    if (path==='/start'){
      selected = null
      $('#history').value = ''
      current = result
      draw(result)
    }
  } catch (err) {$('#message').textContent=err.message}
  pending = false
  update()
}
$('#work').onsubmit = e => {e.preventDefault();action('/start')}
$('#stop').onclick = () => action('/stop')
$('#export').onclick = () => {
  const r = selected || current
  const a = document.createElement('a')
  a.href = URL.createObjectURL(new Blob([JSON.stringify(r,null,2)],{type:'application/json'}))
  a.download = 'linksnap-'+r.id+'.json'
  a.click()
  setTimeout(()=>URL.revokeObjectURL(a.href),1000)
}
draw()
update()
poll()
