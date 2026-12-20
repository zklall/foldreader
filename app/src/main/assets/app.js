'use strict'
const $ = s=>document.querySelector(s)
const esc = s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))
const paths={
  shelf:'M4 4v16 M9 4v16 M14 5l5 15 M4 8h5',
  source:'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0 M16 8l-2.5 5.5L8 16l2.5-5.5Z',
  mark:'M6 4q0-1 1-1h10q1 0 1 1v17l-6-4-6 4Z',
  search:'M17 10.5a6.5 6.5 0 1 1-13 0 6.5 6.5 0 1 1 13 0 M15 15l6 6',
  add:'M5 12h14M12 5v14', close:'M6 6l12 12 M18 6L6 18',
  more:'M5 12h.2M12 12h.2M19 12h.2',
  list:'M4 6h2m4 0h10M4 12h2m4 0h10M4 18h2m4 0h10',
  grid:'M4 4h6v6H4z M14 4h6v6h-6z M4 14h6v6H4z M14 14h6v6h-6z',
  book:'M12 6Q8 3 2 4v15q6-1 10 2 4-3 10-2V4q-6-1-10 2v15',
  back:'M15 5l-7 7 7 7',next:'M9 5l7 7-7 7',
  file:'M3 7V5q0-1 1-1h6l2 3h8q1 0 1 1v11H3ZM9 13h6M12 10v6',
  tag:'M3 4h9l9 9-8 8-10-10Z M8 8h.5',
  check:'M4 12l5 5L20 6',download:'M12 3v12m-5-5 5 5 5-5M4 16v4h16v-4'
}
function icon(name) {
  return `<svg aria-hidden="true" viewBox="0 0 24 24" class="i ${name}"><path d="${paths[name]}"/></svg>`
}
function btn(act,pic,label,cls=''){
  return `<button class="icon ${cls}" data-act="${act}" aria-label="${label}">${icon(pic)}</button>`
}
const state=JSON.parse(localStorage.getItem('library')||'{}')
state.books??={}
let tab='shelf',books=[],tag='',keyword='',searching=false,editing,toastTimer
const save=()=>localStorage.setItem('library', JSON.stringify(state))
const info=b=>state.books[b.id]??={marks:[]}
const tags=b=>info(b).tags??b.tags??[]
const percent=b=>info(b).percent??0
const progress=b=>percent(b)===100?'已读完':info(b).read?`已读 ${percent(b)}%`:'未读'
function refresh(){
  books=[...JSON.parse(Device.books()), ...samples].filter(b=>!info(b).hidden)
    .sort((a,b)=>(info(b).read||b.added||0)-(info(a).read||a.added||0))
}
function notify(s){
  const t=$('#toast')
  t.hidden=false;t.textContent=s
  clearTimeout(toastTimer);toastTimer=setTimeout(()=>t.hidden=true,2400)
}
function busy(on){if(on) notify('正在导入…')}
function imported(){switchTab('shelf');notify('已加入本地书架')}
function switchTab(t){
  tab=t;keyword=tag='';searching=false
  dismiss();render();window.scrollTo(0,0)
}
function modal(label,html){
  $('#sheet').innerHTML=`<div class="row"><h2>${esc(label)}</h2>${btn('dismiss','close','关闭')}</div>${html}`
  $('#shade').hidden=false
  $('#sheet').scrollTop=0
}
function dismiss(){$('#shade').hidden=true}
function cover(b){
  const index=samples.findIndex(x=>x.id===b.id)
  const n=index<0?parseInt(b.id.slice(0,2),16)%5:index
  return `<div class="cover c${n}"><strong>${esc(Array.from(b.title).slice(0,10).join(''))}</strong><span>${esc(b.format)}</span>
    <svg viewBox="0 0 120 160" preserveAspectRatio="none">
      <circle cx="36" cy="63" r="${n===1?23:15}" fill="var(--sun)"/>
      <path fill="var(--far)" d="M0 83L19 91 31 89 52 102 81 89 120 103V160H0Z"/>
      <path fill="var(--mid)" d="M0 124L26 108 36 110 58 97 63 99 87 86 106 89 120 80V160H0Z"/>
      <path fill="var(--near)" d="M0 94L25 110 39 108 62 123 86 115 120 131V160H0Z"/>
      <path fill="none" stroke="var(--paper)" opacity=".5" d="M0 128h70m-52 5h28m24 3h50m-43 5h28m-95 4h59"/>
    </svg></div>`
}
function hero(b){
  return `<button class="hero" data-act="open" data-id="${b.id}">
    <small>${icon('book')} ${info(b).read?'继续阅读':b.added?'新入书架':'今日选读'}</small>
    <strong>${esc(b.title)}</strong><span>${esc(b.author||b.format)}</span>
    <b>${info(b).read?progress(b):'开始阅读'} ${icon('next')}</b></button>`
}
function chips(){
  const all=[...new Set(books.flatMap(tags))]
  return ['' ,...all].map(t=>`<button class="chip ${t===tag?'active':''}" data-act="filter" data-tag="${esc(t)}">${esc(t||'全部')}</button>`).join('')
}
function results(){
  const q=keyword.trim().toLowerCase()
  const found=books.filter(b=>(!tag||tags(b).includes(tag)) &&
    (q.startsWith('#')?tags(b):[b.title,b.author,...tags(b)]).some(s=>s?.toLowerCase().includes(q.replace(/^#/,''))))
  $('#count').textContent=found.length
  $('#grid').innerHTML=found.map(b=>`<article data-id="${b.id}">
    <button class="item" data-act="open">${cover(b)}
      <div class="meta"><h3>${esc(b.title)}</h3><span>${esc(b.author||b.format)}</span>
      <div class="sub">${progress(b)}</div></div>
    </button>${btn('edit','more','管理书籍')}</article>`).join('') ||
    `<div class="empty">${icon('book')}<p>${books.length?'没有匹配的书籍':'书架还是空的'}</p><button class="primary" data-act="${q?'online':'pick'}">${q?'去书源搜索':'导入本地书籍'}</button></div>`
}
function render(){
  refresh()
  const nav=[['shelf','书架'],['source','书源'],['mark','书签']]
  $('#nav').innerHTML=nav.map(([k,v])=>`<button class="${tab===k?'active':''}" data-act="${k}">${icon(k)}${v}</button>`).join('')
  let title=tab==='shelf'?'折页':nav.find(v=>v[0]===tab)[1]
  $('#app').innerHTML=`<header class="row"><h1>${tab==='shelf'?'<i class="logo"></i>':''}${title}</h1>
    ${tab==='shelf'?btn('search','search','搜索')+btn('add','add','添加书籍','round'):''}</header><div id="view"></div>`
  if(tab==='mark') return marks(false)
  if(tab==='source') return source()
  $('#view').innerHTML=`${searching?`<div class="input">${icon('search')}<input id="q" type="search" placeholder="书名、作者或 #标签" value="${esc(keyword)}">${btn('search','close','结束搜索')}</div>`:books.length?hero(books[0]):''}
    <div class="row heading"><h2>我的书架 <small id="count"></small></h2>${btn('view',state.list?'grid':'list','切换视图')}</div>
    <div id="chips">${chips()}</div>
    <section id="grid" class="${state.list?'list':''}"></section>`
  results()
  if(searching){
    $('#q').oninput=e=>{keyword=e.target.value;results()}
    $('#q').focus()
  }
}
function source(){
  $('#view').innerHTML=`<div class="sourceHero"><h2>Z-Library</h2><p>在站内登录，下载后离线阅读</p></div>
    <label>书源地址<input id="host" type="url" placeholder="输入你信任的 HTTPS 域名" value="${esc(state.host)}" autocapitalize="none"></label>
    <p class="hint">请核对域名后再登录。密码由站点处理，登录状态保存在此设备。</p>
    <button class="primary full" data-act="login">登录 / 打开 Z-Library ${icon('next')}</button>
    <form id="remote"><label>站内搜索<input id="query" type="search" placeholder="输入书名、作者或关键词" value="${esc(keyword)}"></label>
    <button class="full outline">${icon('search')} 搜索书源</button></form>
    <p class="hint">如站内搜索地址已变更，可从首页搜索。选择 EPUB、PDF 或 TXT 下载，确认后将加入书架。</p>
    <button class="link" data-act="logout">清除书源登录信息</button>`
  $('#remote').onsubmit=e=>{e.preventDefault();connect($('#query').value)}
}
function connect(q){
  let url=$('#host').value.trim()
  if(!url) return notify('请先填写书源地址')
  try{
    const u=new URL(url.includes('://')?url:'https://'+url)
    if(u.protocol!=='https:'||u.username||u.password||u.hostname==='reader.invalid'||!u.hostname.includes('.')) throw Error()
    state.host=u.origin;save();$('#host').value=u.origin
    Device.source(u.origin,q)
  } catch{notify('请输入有效的 HTTPS 域名')}
}
function edit(b){
  editing=b
  modal(b.title,`<p class="hint">${esc(b.author)} · ${b.format} · ${b.bytes?(b.bytes/1048576).toFixed(2)+' MB':'内置选集'}</p>
    <label>标签<input id="tags" value="${esc(tags(b).join('，'))}" placeholder="用逗号分隔多个标签"></label>
    <button class="primary full" data-act="saveTags">保存标签</button>
    <button class="danger" data-act="delete">从书架移除</button>`)
}
document.addEventListener('click',e=>{
  if(e.target===$('#shade'))return dismiss()
  const el=e.target.closest('[data-act]')
  if(!el)return
  const act=el.dataset.act,id=el.closest('[data-id]')?.dataset.id
  const b=books.find(x=>x.id===id)
  switch(act){
    case 'shelf': case 'source': case 'mark':return switchTab(act)
    case 'dismiss':return dismiss()
    case 'pick':dismiss();return Device.pick()
    case 'search':searching=!searching;keyword='';return render()
    case 'view':state.list=!state.list;save();return render()
    case 'filter':tag=el.dataset.tag;$('#chips').innerHTML=chips();return results()
    case 'online':tab='source';return render()
    case 'login':return connect('')
    case 'logout':Device.clearSession();return
    case 'add':return modal('添加书籍',`<button class="choice" data-act="pick">${icon('file')}本地导入 <small>EPUB / PDF / TXT</small></button>
      <button class="choice" data-act="source">${icon('source')}从 Z-Library 下载</button>`)
    case 'edit':return edit(b)
    case 'saveTags':
      info(editing).tags=[...new Set($('#tags').value.split(/[,，、]/).map(x=>x.trim()).filter(Boolean))]
      save();tag='';dismiss();return render()
    case 'delete':return modal('移除这本书？','<p>本地副本、书签和阅读进度将一同移除。</p><button class="danger" data-act="confirm">确认移除</button>')
    case 'confirm':
      if(editing.added){Device.remove(editing.id);delete state.books[editing.id]}
      else state.books[editing.id]={hidden:true,marks:[]}
      save();return switchTab('shelf')
    case 'open':return openBook(b)
    default:readerEvent(act,el,b)
  }
})
function back(){
  if(!$('#shade').hidden)return dismiss()
  if(!$('#reader').hidden)return closeBook()
  if(tab!=='shelf'||searching||tag)return switchTab('shelf')
  Device.exit()
}
render()
