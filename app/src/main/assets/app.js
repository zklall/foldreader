'use strict'
const $ = s=>document.querySelector(s)
const esc = s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))
const state=JSON.parse(localStorage.getItem('library')||'{}')
state.books??={}
let tab='shelf',books=[],category='',keyword='',searching=false,editing,toastTimer
const save=()=>localStorage.setItem('library', JSON.stringify(state))
// The old bundled books used short IDs. Imported files always use a SHA-256 ID.
const legacyIds=['hills','moon','poems']
if('host' in state || legacyIds.some(id=>id in state.books)){
  delete state.host
  for(const id of legacyIds)delete state.books[id]
  save()
}
const info=b=>state.books[b.id]??={marks:[]}
const genres=[
  ['科幻',/科幻|科学幻想|science[- ]fiction|sci[- ]?fi\b|space opera|cyberpunk/i],
  ['侦探小说',/侦探|偵探|推理|探案|detective|whodunit|mystery fiction/i],
  ['严肃文学',/严肃文学|嚴肅文學|纯文学|純文學|literary fiction|belles.lettres/i],
  ['悬疑惊悚',/悬疑|懸疑|惊悚|惊险|惊恐|犯罪|恐怖|mysteries|mystery|thriller|horror|crime fiction/i],
  ['奇幻',/奇幻|玄幻|魔幻|fantasy/i],
  ['历史小说',/历史小说|歷史小說|historical fiction|historical novels?/i],
  ['言情小说',/爱情小说|言情|浪漫小说|romance|love stories/i],
  ['武侠',/武侠|武俠|wuxia/i],
  ['古典文学',/古文|古典文学|古典文學|classical literature|classics\b/i],
  ['散文随笔',/散文|随笔|隨筆|游记|essays?\b|prose\b/i],
  ['诗歌',/诗歌|詩歌|诗词|诗集|唐诗|poetry|poems?\b/i],
  ['戏剧',/戏剧|劇本|drama|plays\b/i],
  ['传记回忆录',/传记|傳記|回忆录|自传|biograph(y|ies)|memoir/i],
  ['纪实文学',/纪实文学|报告文学|literary non.?fiction|reportage/i],
  ['儿童文学',/儿童文学|童话|少儿|children.s (fiction|literature)/i]
]
const tags=b=>[...new Set([...(b.sourceTags||[]),...(b.tags||[]),...(info(b).tags||[])])]
function automaticGenres(b){
  for(const labels of [b.sourceTags,b.tags,info(b).tags]){
    if(!labels?.length)continue
    const mapped=genres.filter(([,pattern])=>labels.some(x=>pattern.test(x))).map(([name])=>name)
    if(mapped.length)return mapped
  }
  return ['未分类']
}
const categories=b=>info(b).categories??automaticGenres(b)
const genreNames=()=>[...new Set([...genres.map(([name])=>name),...books.flatMap(categories),'未分类'])]
let chosen
const percent=b=>info(b).percent??0
function refresh(){
  books=JSON.parse(Device.books())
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
  tab=t;keyword=category='';searching=false
  dismiss();render();window.scrollTo(0,0)
}
function modal(label,html){
  $('#sheet').innerHTML=`<div class="row sheet-head"><h2 id="sheet-title">${esc(label)}</h2>${btn('dismiss','close','关闭')}</div>${html}`
  $('#shade').hidden=false
  document.body.classList.add('dialog')
  $('#sheet').scrollTop=0
}
function dismiss(){
  $('#shade').hidden=true
  document.body.classList.remove('dialog')
  $('#sheet').replaceChildren()
}
function inkCover(b){
  const index=parseInt(b.id.slice(0,2),16)%3
  const short=Array.from(b.title).slice(0,9).join('')
  return `<div class="cover c${index}" aria-hidden="true"><strong>${esc(short)}</strong></div>`
}
function coverPhoto(b){
  if(!b.cover || !/^[a-f0-9]{64}$/.test(b.id))return ''
  return `<img class="original" data-book="${b.id}" alt="" decoding="async" loading="lazy" src="/${b.id}/cover?v=${encodeURIComponent(b.cover)}">`
}
function cover(b){
  const photo=coverPhoto(b)
  return photo?`<div class="cover photo" aria-hidden="true">${photo}</div>`:inkCover(b)
}
// Only use the fallback after the local image fails. Never overlay text on original artwork.
document.addEventListener('error',event=>{
  const img=event.target
  if(!img.matches?.('img.original'))return
  const book=books.find(b=>b.id===img.dataset.book)
  if(!book)return
  book.cover=''
  if(img.parentElement?.classList.contains('hero')){
    img.parentElement.classList.remove('with-photo')
    img.remove()
  }else if(img.parentElement?.classList.contains('photo')){
    img.parentElement.outerHTML=inkCover(book)
  }
},true)
function bar(value){
  return `<span class="track" aria-hidden="true"><i style="width:${value}%"></i></span>`
}
function hero(b){
  const started=info(b).read
  const photo=coverPhoto(b)
  return `<button class="hero${photo?' with-photo':''}" data-act="open" data-id="${b.id}">
    ${photo}
    <strong>${esc(b.title)}</strong>
    <span class="by">${esc(b.author||b.format)}</span>
    <span class="cta">${icon('book')}${started?'继续阅读':'开始阅读'}</span>
    ${started?`<span class="hero-progress">${bar(percent(b))}${percent(b)}%</span>`:''}
  </button>`
}
function genreButton(name,act,active=false){
  const key=act==='genre'?'genre':'category'
  return `<button class="genre-tile ${active?'active':''}" data-act="${act}" data-${key}="${esc(name)}"
    ${act==='findGenre'?'':`aria-pressed="${active}"`}>${icon(genreIcon[name]||'tag')}${esc(name||'全部')}</button>`
}
function categoriesPanel(){
  return ['',...genreNames()].map(t=>genreButton(t,'filter',t===category)).join('')
}
function chips(){
  return ['',...genreNames()].map(t=>`<button class="chip ${t===category?'active':''}" aria-pressed="${t===category}" data-act="filter" data-category="${esc(t)}">${esc(t||'全部')}</button>`).join('')
}
function results(){
  const q=keyword.trim().toLowerCase()
  const found=books.filter(b=>(!category||categories(b).includes(category)) &&
    (q.startsWith('#')?tags(b):[b.title,b.author,...categories(b),...tags(b)]).some(s=>s?.toLowerCase().includes(q.replace(/^#/,''))))
  $('#count').textContent=found.length
  $('#grid').innerHTML=found.map(b=>`<article data-id="${b.id}">
    <button class="item" data-act="open">
      <div class="jacket">${cover(b)}${info(b).read?bar(percent(b)):''}</div>
      <div class="meta">
        <h3>${esc(b.title)}</h3>
        <div class="caption">${esc(categories(b)[0])}</div>
        ${state.list?`<div class="by">${esc(b.author||b.format)}</div>`:''}
        ${info(b).read?`<span class="amount">${percent(b)}%</span>`:''}
      </div>
    </button>${btn('edit','more','管理书籍')}</article>`).join('') ||
    `<div class="empty">${icon('book')}<p>${category&&!q?'暂无「'+esc(category)+'」':'未找到书籍'}</p>
    <button class="primary" data-act="online">${icon('source')}搜索书源</button></div>`
}
function render(){
  refresh()
  const nav=[['shelf','书架'],['source','书源'],['mark','书签']]
  $('#nav').innerHTML=nav.map(([k,v])=>`<button ${tab===k?'aria-current="page"':''} data-act="${k}">${icon(k)}${v}</button>`).join('')
  const onShelf=tab==='shelf'
  const title=onShelf?'折页':nav.find(v=>v[0]===tab)[1]
  let actions=''
  if(onShelf){
    if(!searching)actions+=btn('preferences','gear','设置')
    if(books.length){
      if(!searching)actions+=btn('search','search','搜索')
      actions+=btn('add','add','添加书籍','round')
    }
  }else if(tab==='source' && state.sourceOpened){
    actions=btn('logout','logout','清除登录')
  }
  $('#app').innerHTML=`<header class="row"><h1>${onShelf?'<i class="logo" aria-hidden="true"></i>':''}${title}</h1>
    ${actions}</header><div id="view"></div>`
  if(tab==='mark') return marks(false)
  if(tab==='source') return source()
  if(!books.length){
    $('#view').innerHTML=`<section class="first-book" aria-label="空书架">
      <button class="primary" data-act="pick">${icon('file')}本地导入</button>
      <button class="primary" data-act="source">${icon('source')}书源下载</button>
    </section>`
    return
  }
  const field=`<div class="input">${icon('search')}<input id="q" aria-label="搜索书架" type="search" placeholder="书名、作者、#标签" value="${esc(keyword)}">${btn('search','close','结束搜索')}</div>`
  $('#view').innerHTML=`${searching?field:hero(books[0])}
    <div class="row heading"><h2>书架 <span id="count"></span></h2>${btn('categories','filter','文学分类')}${btn('view',state.list?'grid':'list',state.list?'网格视图':'列表视图')}</div>
    <div id="chips">${chips()}</div>
    <section id="grid" class="${state.list?'list':''}"></section>`
  results()
  if(category)$('#chips .active')?.scrollIntoView({block:'nearest',inline:'nearest'})
  if(searching){
    $('#q').oninput=e=>{keyword=e.target.value;results()}
    $('#q').focus()
  }
}
function preferences(){
  modal('设置',`
    <button class="choice" role="switch" aria-checked="${state.autoUpdates!==false}" data-act="autoUpdates">
      自动检查更新<span class="toggle"></span></button>
    <button class="choice" data-act="about">关于折页${icon('next')}</button>`)
}
let update={phase:'idle'},autoPending=false
function checkUpdates(automatic=false){
  if(automatic && (state.autoUpdates===false || Date.now()-(state.checkedAt||0)<86400000))return
  autoPending=automatic
  state.checkedAt=Date.now()
  save()
  Update.check()
}
function about(){
  modal('关于折页',`<div class="row version"><span>当前版本</span>v${esc(Update.version())}</div>
    <div class="row version"><span>内置字体</span>小米 MiSans</div>
    <div id="update-panel"></div>`)
  renderUpdate()
}
function updateView(phase,detail,version,progress){
  const prompt=autoPending && state.autoUpdates!==false && phase==='available'
  if(phase!=='checking')autoPending=false
  update={phase,detail,version,progress}
  if($('#update-panel'))renderUpdate()
  else if(prompt && tab==='shelf' && !searching && $('#shade').hidden && $('#reader').hidden && !document.hidden){
    modal('发现新版本','<div id="update-panel"></div>')
    renderUpdate()
  }
}
function renderUpdate(){
  const {phase,detail,version,progress}=update
  const [status,action,pic,label]={
    idle:['','checkUpdate','updates','检查更新'],
    checking:['正在检查更新…'],
    latest:['已是最新版本','checkUpdate','updates','检查更新'],
    available:[`折页 v${version}`,'downloadUpdate','download','下载更新'],
    loading:[progress===100?'正在校验…':`正在下载 ${progress}%`],
    ready:[`v${version} 校验通过`,'installUpdate','updates','覆盖安装'],
    error:['','checkUpdate','updates','重试']
  }[phase]
  $('#update-panel').innerHTML=`
    ${status||detail?`<div role="status">${esc(detail||status)}</div>`:''}
    ${phase==='loading'?bar(progress):''}
    ${action?`<button class="primary full" data-act="${action}">${icon(pic)}${label}</button>`:''}`
}
// Public Z-Library directory paths are independent of local shelf tags.
const directory={
  科幻:'science-fiction',侦探小说:'detective-fiction',严肃文学:'literary-fiction',
  悬疑:'mystery',奇幻:'fantasy',历史小说:'historical-fiction',反乌托邦:'dystopian-fiction',
  惊悚:'thriller',言情小说:'romance',武侠:'wuxia',
  古典文学:'classics',散文随笔:'essays',诗歌:'poetry',
  戏剧:'drama',传记:'biography',非虚构:'nonfiction',
  儿童文学:'children-s-literature',历史:'history',文学:'literature',
  心理学:'psychology',哲学:'philosophy',艺术:'art'
}
const categoryName=slug=>Object.keys(directory).find(name=>directory[name]===slug)
const remoteTiles=names=>names.map(name=>genreButton(name,'findGenre')).join('')
function drawHistory(){
  const panel=$('#recent')
  if(!panel)return
  const items=state.recent||[]
  panel.hidden=!items.length
  panel.innerHTML=items.length?`<div class="row heading"><h2>最近搜索</h2>
    ${btn('clearHistory','trash','清空搜索历史')}</div>
    <div class="recent-list">${items.map(({q,category},i)=>
      `<button data-act="repeatSearch" data-index="${i}">${icon(category?'tag':'search')}<span>${esc(categoryName(category)||q)}</span></button>`).join('')}</div>`:''
}
function rememberSearch(q,category){
  if(!q&&!category)return
  state.recent=[{q,category},...(state.recent||[]).filter(item=>
    item.category!==category||item.q.toLowerCase()!==q.toLowerCase())].slice(0,10)
  save()
  drawHistory()
}
function source(){
  const targets=remoteTiles(Object.keys(directory).slice(0,6))
  $('#view').innerHTML=`<div class="sources">
    <section class="connect">
      <div class="source-title"><h2>Z-Library</h2>
      <button data-act="login" class="primary">${icon('user')}${Device.signedIn?.()?'已登录':'登录'}</button></div>
    </section>
    <section class="find">
      <form id="remote" class="input">${icon('search')}<input id="query" type="search" aria-label="搜索书源" placeholder="搜书名或作者" value="${esc(keyword)}">
        <button class="icon round" aria-label="搜索书源" type="submit">${icon('forward')}</button>
      </form>
      <section id="recent" hidden></section>
      <div class="row heading"><h2>按分类找书</h2>${btn('allGenres','grid','所有分类')}</div>
      <div class="tiles">${targets}</div>
    </section></div>`
  drawHistory()
  catalog.mount()
  $('#remote').onsubmit=e=>{e.preventDefault();connect($('#query').value)}
}
function connect(q,login=false,{category='',order='',page=1,reuse=false}={}){
  if(catalog.busy())return
  keyword=q.trim()
  if(!login && !keyword && !category)return
  if(!state.sourceOpened){
    state.sourceOpened=true
    save()
    render()
  }
  const language=state[category?'categoryLanguage':'searchLanguage']??(category?'prefer':'')
  Device.source(keyword,login,category,order,page,state.resultLimit||20,reuse,language)
}
function genrePicker(){
  return ['自动分类',...genreNames()].map(name=>genreButton(name,'genre',name==='自动分类'?!chosen:chosen?.includes(name))).join('')
}
function tagRow(label,values){
  if(!values?.length)return ''
  return `<details class="source-tags"><summary>${icon('tag')}${label}<span>${values.length}</span>${icon('next')}</summary>
    <div class="tags">${values.map(t=>`<button data-act="lookup" data-tag="${esc(t)}">#${esc(t)}</button>`).join('')}</div></details>`
}
function edit(b){
  editing=b;chosen=info(b).categories?.slice()
  const details=[b.author,b.format,b.bytes?(b.bytes/1048576).toFixed(2)+' MB':''].filter(Boolean)
  modal(b.title,`<div class="details">${esc(details.join(' · '))}</div>
    <details class="genres"><summary>${icon('grid')}分类<span id="selected">${esc((chosen||automaticGenres(b)).join('、'))}</span>${icon('next')}</summary>
    <div id="picker" class="tiles">${genrePicker()}</div></details>
    ${tagRow('Z-Library',b.sourceTags)}
    ${tagRow(b.format,b.tags)}
    <div class="input">${icon('tag')}<input id="tags" aria-label="自定义标签" placeholder="添加标签" value="${esc((info(b).tags||[]).join('，'))}"></div>
    <div class="actions">${btn('delete','trash','移除书籍')}<button class="primary" data-act="saveTags">${icon('check')}保存</button></div>`)
}
document.addEventListener('click',e=>{
  if(e.target===$('#shade'))return dismiss()
  const el=e.target.closest('[data-act]')
  if(!el)return
  const act=el.dataset.act,id=el.closest('[data-id]')?.dataset.id
  const b=books.find(x=>x.id===id)
  switch(act){
    case 'shelf': case 'source': case 'mark':return switchTab(act)
    case 'preferences':return preferences()
    case 'autoUpdates':
      state.autoUpdates=state.autoUpdates===false
      save();el.setAttribute('aria-checked',state.autoUpdates)
      return
    case 'about':return about()
    case 'checkUpdate':return checkUpdates()
    case 'downloadUpdate':return Update.download()
    case 'installUpdate':return Update.install()
    case 'dismiss':return dismiss()
    case 'pick':dismiss();return Device.pick()
    case 'search':searching=!searching;keyword='';return render()
    case 'view':state.list=!state.list;save();return render()
    case 'categories':return modal('文学分类',`<div class="tiles">${categoriesPanel()}</div>`)
    case 'filter':
      category=el.dataset.category
      dismiss()
      $('#chips').innerHTML=chips()
      $('#chips .active').scrollIntoView({block:'nearest',inline:'nearest'})
      return results()
    case 'genre':{
      const name=el.dataset.genre
      if(name==='自动分类') chosen=undefined
      else if(name==='未分类') chosen=['未分类']
      else {
        chosen=(chosen||[]).filter(x=>x!=='未分类')
        chosen=chosen.includes(name)?chosen.filter(x=>x!==name):[...chosen,name]
        if(!chosen.length)chosen=undefined
      }
      $('#picker').innerHTML=genrePicker()
      $('#selected').textContent=(chosen||automaticGenres(editing)).join('、')
      return
    }
    case 'allGenres':return modal('按分类找书',`<div class="tiles">${remoteTiles(Object.keys(directory))}</div>`)
    case 'findGenre':
      dismiss()
      return connect('',false,{category:directory[el.dataset.category]})
    case 'repeatSearch':{
      const item=state.recent[+el.dataset.index]
      return connect(item.q,false,{category:item.category})
    }
    case 'clearHistory':
      delete state.recent
      keyword=$('#query').value=''
      save();return drawHistory()
    case 'online':keyword=keyword.trim().replace(/^#/,'')||category;tab='source';return render()
    case 'login':return connect('',true)
    case 'logout':return modal('清除登录和已保存的密码？',`<button class="primary full" data-act="clear">${icon('logout')}确认清除</button>`)
    case 'clear':dismiss();catalog.reset();Device.clearSession();delete state.sourceOpened;save();return render()
    case 'add':return modal('添加书籍',`<div class="duo"><button data-act="pick">${icon('file')}本地导入</button>
      <button data-act="source">${icon('download')}书源下载</button></div>`)
    case 'edit':return edit(b)
    case 'lookup':
      keyword='#'+el.dataset.tag;category='';searching=true;dismiss();return render()
    case 'saveTags':
      info(editing).tags=[...new Set($('#tags').value.split(/[,，、]/).map(x=>x.trim()).filter(Boolean))]
      info(editing).categories=chosen
      save();category='';dismiss();return render()
    case 'delete':return modal('移除这本书？',`<p>本地副本、书签和进度将一同移除。</p><button class="primary full" data-act="confirm">${icon('trash')}确认移除</button>`)
    case 'confirm':
      Device.remove(editing.id)
      delete state.books[editing.id]
      save();return switchTab('shelf')
    case 'open':return openBook(b)
    default:readerEvent(act,el,b)
  }
})
function back(){
  if(locked()){
    reader.querySelector('[data-act=unlock] .i').animate(
      [{opacity:1},{opacity:.3},{opacity:1}],{duration:360,iterations:2})
    return
  }
  if(closeNote())return
  if(catalog.back())return
  if($('#update-panel') && $('#sheet .version'))return preferences()
  if(!$('#shade').hidden)return dismiss()
  if(reader.classList.contains('quiet'))return setImmersive(false)
  if(!reader.hidden)return closeBook()
  if(tab!=='shelf'||searching||category)return switchTab('shelf')
  Device.exit()
}
render()
checkUpdates(true)
