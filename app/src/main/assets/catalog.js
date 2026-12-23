'use strict'
// An index is only valid in the native result batch that supplied it.
window.catalog=(()=>{
  const root=$('#catalog'), wide=matchMedia('(min-width:600px)')
  let ticket,rows=[],selected=-1,format='',pending=-1,visible=[],query='',loading=false
  let lang='',category='',order='',page=1,limit=20,more=false
  const orders={'':'默认排序',popular:'最受欢迎',date:'最近添加'}
  const languages={prefer:'中文优先',zh:'仅中文','':'全部语言',en:'英语',ja:'日语',fr:'法语',de:'德语',es:'西班牙语',ru:'俄语'}
  const labels={chinese:'中文',zh:'中文','traditional chinese':'繁体中文',tw:'繁体中文',english:'英文',en:'英文',japanese:'日文',ja:'日文',french:'法文',german:'德文',russian:'俄文',spanish:'西班牙文'}
  const language=b=>labels[b.language?.toLowerCase()]||b.language
  const valid=v=>v && v!=='0'
  const join=values=>values.filter(valid).map(esc).join(' · ')
  function size(b){
    if(!valid(b.size))return ''
    if(!/^\d+$/.test(b.size))return b.size
    return amount(Number(b.size))
  }
  function amount(bytes){
    return bytes<1048576?Math.ceil(bytes/1024)+' KB':Number((bytes/1048576).toFixed(1))+' MB'
  }
  const phases={search:'正在搜索',switch:'正在切换书源',login:'正在重新登录',
    prepare:'正在获取下载链接',download:'正在下载',import:'正在入架',cover:'正在保存封面'}
  let task
  function fisherman(){
    return `<svg class="fisherman" viewBox="0 0 158 80" aria-hidden="true">
      <g fill="#456c63" opacity=".52">
        <path d="M2 60Q40 59 77 60L40 61ZM14 63L64 62 40 64ZM58 65L87 64 76 66Z"/>
        <path d="M5 52Q22 56 61 54Q77 54 90 47L81 57Q66 63 22 59Q12 58 5 52" fill="#203d36" opacity=".23"/>
      </g>
      <g fill="#233c35">
        <path d="M4 49Q37 54 73 50Q85 49 92 43L83 54Q77 59 27 57Q14 57 4 49Z"/>
        <path d="M16 51Q18 36 27 36L42 35Q49 36 51 52L43 53Q44 42 38 39Q42 44 40 52Z"/>
        <path d="M34 38Q27 39 25 50M27 38Q21 40 20 49" fill="none" stroke="#f5efdf" opacity=".58"/>
        <path d="M13 51L14 30 15 51ZM54 51Q56 42 59 38L61 34 65 34 67 42 71 46 69 51Z"/>
        <path d="M60 31Q63 27 66 31L65 35 61 35ZM55 32L63 26 72 32 64 31Z"/>
        <path d="M11 32L17 32 18 38 15 40 11 39Z" fill="#ad503a"/>
        <g class="cast">
          <path d="M61 37L70 39 76 36 76 38 70 43 61 41Z"/>
          <path d="M66 40Q107 23 130 26Q105 25 66 42Z"/>
        </g>
      </g>
      <path class="silk" d="M130 26Q131 42 130 59" stroke="#394c46" stroke-width=".72" fill="none"/>
      <g fill="none" stroke="#386b61" stroke-width=".8">
        <ellipse class="ripple" cx="130" cy="59" rx="24" ry="4"/>
        <ellipse class="ripple echo" cx="130" cy="59" rx="24" ry="4"/>
      </g>
    </svg>`
  }
  function begin(phase){
    stop()
    const el=document.createElement('div')
    el.className=loading?'voyage fishing':'voyage'
    el.innerHTML=`<div class="river" role="progressbar"><i></i>${loading?fisherman():''}</div>
      <div class="voyage-label"><strong role="status"></strong><span></span><b></b></div>
      <button class="resume-task" aria-label="${loading?'查看搜索进度':'查看下载进度'}"></button>`
    el.querySelector('button').onclick=()=>{
      if(root.hidden){
        root.hidden=false
        $('#app').inert=$('#nav').inert=true
        document.body.classList.add('browsing')
      }
      if(pending>=0)select(pending)
      else mount()
    }
    task={el,changed:Date.now(),phase,bytes:0,total:0,timer:setInterval(update,1000)}
    mount()
  }
  function stop(){
    if(!task)return
    clearInterval(task.timer)
    task.el.remove()
    task=null
  }
  function mount(){
    if(!task)return
    const el=task.el
    if(root.hidden){
      $('#remote')?.after(el)
    }else if(loading)root.querySelector('.editions').append(el)
    else if(selected===pending)root.querySelector('.book-action').append(el)
    else root.querySelector('.catalog-list').append(el)
    update()
  }
  function progress(id,index,phase,bytes=0,total=0){
    if(!task||id!==ticket||index!==pending||!phases[phase])return
    Object.assign(task,{phase,bytes,total,changed:Date.now()})
    update()
  }
  function update(){
    const {el,phase,bytes,total,changed}=task
    const age=Math.floor((Date.now()-changed)/1000)
    const stalled=age>=8&&['download','prepare','search'].includes(phase)
    const label=stalled?(phase==='download'?'等待数据':'等待书源响应'):phases[phase]
    const downloading=phase==='download'
    const known=downloading&&total>0
    const ratio=known?Math.min(1,bytes/total):0
    const value=known?Math.floor(ratio*100)+'%':''
    const detail=downloading?amount(bytes)+(known?' / '+amount(total):''):''
    const title=pending>=0&&(root.hidden||selected!==pending)?rows[pending].title:''
    const write=(selector,text)=>{
      const node=el.querySelector(selector)
      if(node.textContent!==text)node.textContent=text
    }
    write('strong',label)
    write('span',title||detail)
    write('b',value||(downloading&&title?detail:''))
    const river=el.querySelector('.river')
    river.setAttribute('aria-label',label)
    river.setAttribute('aria-valuetext',[value,detail].filter(Boolean).join(' ')||label)
    if(known)river.setAttribute('aria-valuenow',Math.floor(ratio*100))
    else river.removeAttribute('aria-valuenow')
    river.style.setProperty('--position',ratio*100+'%')
    el.classList.toggle('waiting',stalled)
  }
  function busy(){
    if(!task)return false
    notify(loading?'正在搜索':'请等待当前下载完成')
    return true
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
  function searching(id,text,slug='',sort='',number=1,count=20,languageFilter=''){
    if(query!==text||category!==slug||order!==sort||lang!==languageFilter)format=''
    lang=languageFilter
    category=slug;order=sort;page=number;limit=count;more=false
    if(page===1)rememberSearch(text,slug)
    $('#toast').hidden=true
    ticket=id;query=text;rows=[];selected=pending=-1;visible=[];loading=true
    document.activeElement?.blur()
    $('#app').inert=$('#nav').inert=true
    root.hidden=false
    document.body.classList.add('browsing')
    root.classList.remove('inspecting')
    root.innerHTML=`<div class="catalog-list">
      <div class="catalog-tools">
        <div class="row"><button class="icon" data-return aria-label="返回书源">${icon('back')}</button>
          <form class="input">${icon('search')}<input type="search" required aria-label="搜书名或作者" value="${esc(text)}" placeholder="${esc(categoryName(slug)||'搜书名或作者')}">
            <button class="icon" aria-label="重新搜索">${icon('forward')}</button></form>
        </div>
        <div class="filter-bar" hidden><div class="formats"></div>
          <button data-menu="language" aria-label="筛选语言">${languages[lang]}${icon('next')}</button>
        </div>
      </div>
      <div class="editions" role="region" aria-label="搜索结果"></div>
      <div class="paging" hidden></div></div><section class="book-info" aria-label="书籍详情" hidden></section>`
    begin('search')
    root.querySelector('form').onsubmit=e=>{
      e.preventDefault()
      const q=e.target.querySelector('input').value.trim()
      if(q)connect(q)
    }
  }
  function results(id,items,hasMore=false,subset=false){
    if(id!==ticket||!loading)return
    stop();loading=false
    if(root.hidden)return close()
    if(subset&&category){
      const input=root.querySelector('.catalog-tools input')
      input.placeholder=categoryName(category)+' · 匹配结果'
      input.setAttribute('aria-label',input.placeholder)
    }
    rows=items;more=hasMore
    paging();list()
  }
  function paging(){
    const panel=root.querySelector('.paging')
    panel.hidden=false
    root.querySelector('.filter-bar').hidden=false
    panel.innerHTML=`<button data-menu="limit" aria-label="每页数量">${icon('list')}${limit} 本</button>
      <div class="page-turn">
      <button class="icon" data-turn="-1" aria-label="上一页" ${page===1?'disabled':''}>${icon('back')}</button>
      <span aria-live="polite">第 ${page} 页</span>
      <button class="icon" data-turn="1" aria-label="下一页" ${more?'':'disabled'}>${icon('next')}</button>
      </div>
      <button data-menu="order" aria-label="排序">${icon('filter')}${orders[order]}</button>`
  }
  function menu(key){
    const options=key==='limit'?[10,20,30,50].map(n=>[n,`每页 ${n} 本`]):
      Object.entries(key==='language'?languages:orders)
    const active=key==='limit'?limit:key==='language'?lang:order
    const popup=document.createElement('div')
    popup.className='catalog-menu'
    popup.innerHTML=`<div class="ink-options pick-${key}">${options.map(([v,label])=>
      `<button data-pick="${key}" data-value="${v}" aria-pressed="${v===active}">${label}${icon('check')}</button>`).join('')}</div>`
    root.querySelector('.catalog-list').append(popup)
  }
  function list(){
    selected=-1
    const formats=['','EPUB','PDF','TXT'].filter(f=>!f||format===f||rows.some(b=>b.format===f))
    visible=rows.map((b,i)=>i).filter(i=>!format||rows[i].format===format)
    root.querySelector('.formats').innerHTML=rows.length?formats.map(f=>
      `<button data-format="${f}" aria-pressed="${f===format}">${f||'全部'}<span>${f?rows.filter(b=>b.format===f).length:rows.length}</span></button>`).join(''):''
    const list=root.querySelector('.editions')
    const filtered=lang&&lang!=='prefer'
    const empty=format?`本页没有 ${format} 版本`:more?'本页没有匹配的版本':filtered?'未找到所选语言的版本':page>1?'已到末页':'未找到可阅读的版本'
    list.innerHTML=visible.map(row).join('')||`<div class="empty">${icon('search')}<p>${empty}</p>
      ${more?`<button class="primary" data-turn="1">继续查找${icon('next')}</button>`:''}</div>`
    list.scrollTop=0
    root.classList.remove('inspecting')
    root.querySelector('.book-info').hidden=true
    if(wide.matches&&visible.length)select(visible[0])
    else mount()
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
      ${b.loaded&&b.resolved===false?'<div class="fetching">书源未找到此版本</div>':
        b.loaded===false?`<button class="reload" data-reload>${icon('updates')}重新加载详情</button>`:
         !b.loaded?'<div class="fetching" role="status">正在获取详情…</div>':''}`
    action()
  }
  function action(){
    const b=rows[selected]
    if(!b){mount();return}
    if(b.resolved===false){
      root.querySelector('.book-action').innerHTML=b.loaded!==undefined?
        `<button class="primary" data-editions>${icon('search')}查找其他版本</button>`:''
      mount()
      return
    }
    const text=b.saved?'打开阅读':b.failed?'下载失败，重试':'下载到书架'
    root.querySelector('.book-action').innerHTML=`<button class="primary" data-save ${pending===selected?'hidden':''} ${pending>=0?'disabled':''}>
      ${icon(b.saved?'book':'download')}${text}</button>`
    mount()
  }
  function details(id,i,data,complete){
    if(id!==ticket||!rows[i]||root.hidden)return
    Object.assign(rows[i],data,{loaded:complete})
    if(selected===i)paint()
  }
  function saved(id,i,bookId){
    if(ticket!==id||pending!==i)return
    stop();pending=-1
    if(root.hidden){
      close();refresh()
      if(tab==='shelf'&&!current)render()
      return notify('已加入本地书架')
    }
    rows[i].saved=bookId
    refresh()
    const el=root.querySelector(`[data-edition="${i}"]`)
    if(el)el.outerHTML=row(i)
    action()
    notify('已加入本地书架')
  }
  function failed(id,expired){
    if(id!==ticket||!task)return
    if(pending>=0)rows[pending].failed=true
    stop();pending=-1;loading=false
    if(expired){close();render();return}
    if(root.hidden)return close()
    if(rows.length)action()
    else {
      paging()
      root.querySelector('.editions').innerHTML=`<div class="empty"><p>${category?'分类加载失败':'搜索失败'}</p><button class="primary" data-retry>重试</button></div>`
    }
  }
  function close(){
    root.hidden=true
    $('#app').inert=$('#nav').inert=false
    document.body.classList.remove('browsing')
    if($('#query'))$('#query').value=query
    if(task)return mount()
    root.replaceChildren()
    ticket=null;rows=[];selected=-1
  }
  function back(){
    if(root.hidden)return false
    const popup=root.querySelector('.catalog-menu')
    if(popup){popup.remove();return true}
    if(!wide.matches&&selected>=0){
      root.classList.remove('inspecting')
      root.querySelector('.book-info').hidden=true
      root.querySelector(`[data-edition="${selected}"]`)?.setAttribute('aria-pressed',false)
      selected=-1;mount()
    }else close()
    return true
  }
  root.addEventListener('click',e=>{
    e.stopPropagation()
    const el=e.target.closest('button')
    if(e.target.closest('.catalog-menu'))root.querySelector('.catalog-menu').remove()
    if(!el)return
    const d=el.dataset
    if('return' in d)return back()
    if('menu' in d){if(!busy())menu(d.menu);return}
    if('pick' in d){
      if(d.pick==='language'){
        if(d.value===lang)return
        state[category?'categoryLanguage':'searchLanguage']=d.value
        save()
        return connect(query,false,{category,order})
      }
      if(d.pick==='limit'){
        if(+d.value===limit)return
        state.resultLimit=+d.value;save()
        return connect(query,false,{category,order,reuse:true})
      }
      if(d.value!==order)connect(query,false,{category,order:d.value})
      return
    }
    if('turn' in d)return connect(query,false,{category,order,page:page+Number(d.turn),reuse:true})
    if('editions' in d)return connect(rows[selected].title)
    if('format' in d){format=d.format;list();return}
    if('edition' in d)return select(+d.edition)
    if('retry' in d)return connect(query,false,{category,order,page,reuse:true})
    if('reload' in d){delete rows[selected].loaded;select(selected);return}
    if('save' in d&&pending<0&&selected>=0){
      const id=rows[selected].saved
      if(id){
        close();switchTab('shelf')
        const b=books.find(item=>item.id===id)
        if(b)openBook(b)
        return
      }
      pending=selected
      begin('prepare')
      action()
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
  function reset(){
    stop();loading=false;pending=-1;close()
  }
  return {searching,results,details,progress,failed,saved,back,layout,mount,busy,reset}
})()
