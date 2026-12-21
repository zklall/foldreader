'use strict'
// An index is only valid in the native result batch that supplied it.
window.catalog=(()=>{
  const root=$('#catalog'), wide=matchMedia('(min-width:600px)')
  let ticket,rows=[],selected=-1,format='',pending=-1,visible=[],query='',loading=false
  const labels={chinese:'中文',zh:'中文',english:'英文',en:'英文',japanese:'日文',ja:'日文',french:'法文',german:'德文'}
  const language=b=>labels[b.language?.toLowerCase()]||b.language
  const valid=v=>v && v!=='0'
  const join=values=>values.filter(valid).map(esc).join(' · ')
  function size(b){
    if(!valid(b.size))return ''
    if(!/^\d+$/.test(b.size))return b.size
    const bytes=Number(b.size)
    return bytes<1048576?Math.ceil(bytes/1024)+' KB':Number((bytes/1048576).toFixed(1))+' MB'
  }
  function jacket(i){
    const b=rows[i]
    if(!b.cover)return inkCover({id:i.toString(16),title:b.title})
    return `<div class="cover photo" aria-hidden="true"><img loading="lazy" decoding="async" alt=""
      data-preview="${i}" src="/preview/${ticket}/${i}"></div>`
  }
  root.addEventListener('error',e=>{
    const img=e.target
    if(!root.contains(img)||!img.hasAttribute?.('data-preview'))return
    const i=Number(img.dataset.preview)
    rows[i].cover=false
    img.parentElement.outerHTML=jacket(i)
  },true)
  function row(i){
    const b=rows[i]
    return `<button class="edition" data-edition="${i}" aria-pressed="${selected===i}">
      ${jacket(i)}
      <span class="record">
        <strong>${esc(b.title)}</strong>
        ${b.author?`<span class="by">${esc(b.author)}</span>`:''}
        <small>${join([b.publisher,b.year])}</small>
        <span class="binding"><b>${esc(b.format)}</b>${join([language(b),size(b)])}
          ${b.saved?`<em>${icon('check')}已入架</em>`:''}</span>
      </span>${icon('next')}</button>`
  }
  function searching(id,text){
    ticket=id;query=text;rows=[];selected=pending=-1;format='';visible=[];loading=true
    document.activeElement?.blur()
    $('#app').inert=$('#nav').inert=true
    root.hidden=false
    document.body.classList.add('browsing')
    root.classList.remove('inspecting')
    root.innerHTML=`<div class="catalog-list">
      <div class="catalog-tools">
        <div class="row"><button class="icon" data-return aria-label="返回书源">${icon('back')}</button>
          <form class="input">${icon('search')}<input type="search" required aria-label="搜书名或作者" value="${esc(text)}">
            <button class="icon" aria-label="重新搜索">${icon('forward')}</button></form>
        </div>
        <div class="formats"></div>
      </div>
      <div class="editions" role="region" aria-label="搜索结果"><div class="empty" role="status">正在搜索…</div></div>
      </div><section class="book-info" aria-label="书籍详情" hidden></section>`
    root.querySelector('form').onsubmit=e=>{
      e.preventDefault()
      const q=e.target.querySelector('input').value.trim()
      if(q&&!loading&&pending<0)connect(q)
    }
  }
  function results(id,items){
    if(id!==ticket||root.hidden)return
    loading=false;rows=items
    list()
  }
  function list(){
    selected=-1
    const formats=['','EPUB','PDF','TXT'].filter(f=>!f||rows.some(b=>b.format===f))
    visible=rows.map((b,i)=>i).filter(i=>!format||rows[i].format===format)
    root.querySelector('.formats').innerHTML=rows.length?formats.map(f=>
      `<button data-format="${f}" aria-pressed="${f===format}">${f||'全部'}<span>${f?rows.filter(b=>b.format===f).length:rows.length}</span></button>`).join(''):''
    const list=root.querySelector('.editions')
    list.innerHTML=visible.map(row).join('')||`<div class="empty">${icon('search')}<p>未找到可阅读的版本</p></div>`
    list.scrollTop=0
    root.classList.remove('inspecting')
    root.querySelector('.book-info').hidden=true
    if(wide.matches&&visible.length)select(visible[0])
  }
  function select(i){
    if(!rows[i])return
    selected=i
    root.classList.add('inspecting')
    root.querySelectorAll('[data-edition]').forEach(el=>el.setAttribute('aria-pressed',Number(el.dataset.edition)===i))
    const pane=root.querySelector('.book-info')
    pane.hidden=false
    pane.innerHTML=`<div class="info-heading"><button class="icon" data-return aria-label="返回搜索结果">${icon('back')}</button>
      <h2>书籍详情</h2></div><div class="info-scroll"></div><div class="book-action"></div>`
    paint()
    Device.sourceDetails(ticket,i)
  }
  function paint(){
    const b=rows[selected]
    const facts=[['格式',b.format],['大小',size(b)],['语言',language(b)],['页数',b.pages]].filter(x=>valid(x[1]))
    root.querySelector('.info-scroll').innerHTML=`
      <div class="edition-hero">
        ${jacket(selected)}
        <h2>${esc(b.title)}</h2>
        ${b.author?`<p>${esc(b.author)}</p>`:''}
        <small>${join([b.publisher,b.year])}</small>
      </div>
      <dl>${facts.map(([key,val])=>`<div><dt>${key}</dt><dd>${esc(val)}</dd></div>`).join('')}</dl>
      ${b.tags?.length?`<div class="subjects">${b.tags.map(t=>`<span>${esc(t)}</span>`).join('')}</div>`:''}
      ${b.description?`<h3>内容简介</h3><p class="synopsis">${esc(b.description)}</p>`:''}
      ${b.isbn?`<small class="isbn">ISBN　${esc(b.isbn)}</small>`:''}
      ${b.loaded===false?`<button class="reload" data-reload>${icon('updates')}重新加载详情</button>`:
         !b.loaded?'<div class="fetching" role="status">正在获取详情…</div>':''}`
    action()
  }
  function action(){
    const b=rows[selected]
    if(!b)return
    const text=b.saved?'打开阅读':pending===selected?'正在下载…':'下载到书架'
    root.querySelector('.book-action').innerHTML=`<button class="primary" data-save ${pending>=0?'disabled':''}>
      ${icon(b.saved?'book':'download')}${text}</button>`
  }
  function details(id,i,data,complete){
    if(id!==ticket||!rows[i]||root.hidden)return
    Object.assign(rows[i],data,{loaded:complete})
    if(selected===i)paint()
  }
  function saved(id,i,bookId){
    if(ticket!==id||root.hidden){imported();return}
    pending=-1
    rows[i].saved=bookId
    refresh()
    const el=root.querySelector(`[data-edition="${i}"]`)
    if(el)el.outerHTML=row(i)
    action()
    notify('已加入本地书架')
  }
  function failed(expired){
    pending=-1;loading=false
    if(expired){close();render();return}
    if(root.hidden)return
    if(rows.length)action()
    else root.querySelector('.editions').innerHTML=`<div class="empty"><p>搜索失败</p><button class="primary" data-retry>重试</button></div>`
  }
  function close(){
    root.hidden=true;root.replaceChildren()
    $('#app').inert=$('#nav').inert=false
    document.body.classList.remove('browsing')
    ticket=null;rows=[];selected=-1
    if($('#query'))$('#query').value=query
  }
  function back(){
    if(root.hidden)return false
    if(!wide.matches&&selected>=0){
      root.classList.remove('inspecting')
      root.querySelector('.book-info').hidden=true
      root.querySelector(`[data-edition="${selected}"]`)?.setAttribute('aria-pressed',false)
      selected=-1
    }else close()
    return true
  }
  root.addEventListener('click',e=>{
    e.stopPropagation()
    const el=e.target.closest('button')
    if(!el)return
    const d=el.dataset
    if('return' in d)return back()
    if('format' in d){format=d.format;list();return}
    if('edition' in d)return select(+d.edition)
    if('retry' in d)return connect(query)
    if('reload' in d){delete rows[selected].loaded;select(selected);return}
    if('save' in d&&pending<0&&selected>=0){
      const id=rows[selected].saved
      if(id){
        close();switchTab('shelf')
        const b=books.find(item=>item.id===id)
        if(b)openBook(b)
        return
      }
      pending=selected;action()
      Device.sourceDownload(ticket,selected)
    }
  })
  function layout(rect){
    if(rect&&rect[3]-rect[1]>innerHeight*.55&&rect[0]>265&&innerWidth-rect[2]>265){
      root.style.setProperty('--divider',rect[0]+'px')
      root.style.setProperty('--gutter',Math.max(0,rect[2]-rect[0])+'px')
    }else{root.style.removeProperty('--divider');root.style.removeProperty('--gutter')}
  }
  wide.addListener(()=>{
    if(root.hidden)return
    if(wide.matches&&visible.length&&selected<0)select(visible[0])
  })
  return {searching,results,details,failed,saved,back,layout}
})()
