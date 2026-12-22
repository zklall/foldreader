'use strict'
// A category is a published link, not a translated title. Keep the last good
// snapshot separate from reading progress and from the local shelf's genres.
const sourceDirectory=(()=>{
  const cacheKey='zlib.directory.v1'
  const byId=new Map(), children=new Map()
  let rows=[],loading=false,failed=false,refreshed=0,branch=''
  const pathId=path=>path?.match(/^\/category\/([1-9]\d{0,9})(?:\/[^/?#\\]+)?\/?$/)?.[1]
  const shorten=s=>s.split(/\s+[-–—>/›»]\s+/).pop()
  const localized=new Map(Object.entries({
    'science fiction':'科幻',fantasy:'奇幻',history:'历史',literature:'文学',art:'艺术',
    philosophy:'哲学',psychology:'心理学',biography:'传记',fiction:'小说',poetry:'诗歌',
    romance:'言情小说',mystery:'悬疑',thriller:'惊悚',computers:'计算机',mathematics:'数学',
    'dystopian fiction':'反乌托邦小说','historical fiction':'历史小说','literary fiction':'严肃文学'
  }))
  const display=name=>localized.get(name.toLowerCase())||name
  const iconFor=item=>categoryArt.render(item,byId.get(item.parent))
  function artFor(path){
    const id=pathId(path)
    return iconFor(byId.get(id)||{id,name:nameOf(path)})
  }
  function nameOf(path){
    const id=pathId(path)
    if(!id)return ''
    const title=byId.get(id)?.label||state.recent?.find(r=>r.category===path)?.name
    if(title)return title
    const slug=path.split('/')[3]
    try{return slug?display(decodeURIComponent(slug).replaceAll('-',' ')):`分类 ${id}`}
    catch{return `分类 ${id}`}
  }
  function fromLink(text){
    try{
      const url=new URL(text)
      if(url.origin!=='https://z-library.biz'||url.username||url.password||!pathId(url.pathname))return null
      const decoded=decodeURIComponent(url.pathname)
      if(!pathId(decoded)||decoded.includes('..')||/[%\x00-\x1f\x7f]/.test(decoded))return null
      const sort=url.searchParams.get('order')
      return {path:url.pathname,order:['popular','date'].includes(sort)?sort:''}
    }catch{return null}
  }
  function build(items){
    byId.clear();children.clear()
    rows=items.map(item=>({...item}))
    for(const item of rows)byId.set(item.id,item)
    for(const item of rows){
      const parent=byId.get(item.parent)?.name||item.group
      const title=parent&&item.name.startsWith(parent+' ')?shorten(item.name):item.name
      item.title=title
      item.label=categoryArt.label(item.id,title)||display(title)
    }
    for(const item of rows){
      if(item.group&&!item.parent){
        const id='group:'+item.group
        if(!byId.has(id))byId.set(id,{id,label:display(item.group),name:item.group})
        item.parent=id
      }
      if(!byId.has(item.parent))item.parent=''
    }
    const assigned=new Set()
    for(const item of rows){
      const root=byId.get(item.parent)
      if(root&&!root.path&&!assigned.has(root.id)){
        assigned.add(root.id)
        add('',root)
      }
      add(item.parent,item)
    }
    function add(id,item){
      if(!children.has(id))children.set(id,[])
      children.get(id).push(item)
    }
  }
  function restore(){
    try{
      const saved=JSON.parse(localStorage.getItem(cacheKey))
      if(saved?.items?.length){build(saved.items);refreshed=saved.sections?saved.time:0}
    }catch{byId.clear();children.clear();rows=[]}
  }
  function request(){
    if(loading||!Device.sourceCategories)return
    loading=true;failed=false
    draw()
    Device.sourceCategories()
  }
  function receive(items){
    loading=false
    failed=!Array.isArray(items)||!items.length
    if(!failed){
      build(items)
      refreshed=Date.now()
      try{localStorage.setItem(cacheKey,JSON.stringify({items,time:refreshed,sections:true}))}catch{}
    }
    draw()
    drawHistory()
    if($('#directory-list'))open(branch)
  }
  function mount(){
    if(!rows.length)restore()
    draw()
    if(!refreshed||Date.now()-refreshed>6*60*60*1000)request()
  }
  function draw(){
    const panel=$('#remote-directory')
    if(!panel)return
    const roots=children.get('')||[]
    const actions=loading?'<span class="dir-wait" role="status">读取中</span>':
      btn('refreshDirectory','updates','刷新分类')
    panel.innerHTML=`<div class="row heading"><h2>按分类找书</h2><div class="dir-actions">
      ${actions}${roots.length?btn('allGenres','grid','所有分类'):''}</div></div>
      ${failed?`<div class="dir-status" role="status">${roots.length?'已显示上次同步的分类':'分类暂不可用'}<button data-act="refreshDirectory">重试</button></div>`:''}
      <div class="tiles">${roots.slice(0,6).map(item=>`<button class="genre-tile" data-act="findGenre" data-key="${esc(item.id)}">
      ${iconFor(item)}<span>${esc(item.label)}</span></button>`).join('')}</div>`
  }
  function row(item,search=false){
    const parent=search&&byId.get(item.parent)
    return `<button class="dir-row" data-act="findGenre" data-key="${esc(item.id)}">${iconFor(item)}
      <span>${parent?`<small>${esc(parent.label)} · </small>`:''}${esc(item.label)}</span>
      ${children.has(item.id)?icon('next'):''}</button>`
  }
  function open(id=''){
    const item=byId.get(id)
    branch=item&&children.has(id)?id:''
    modal(branch?item.label:'按分类找书',`<div class="dir-bar">
      ${branch?btn('upDirectory','back','上一级'):''}
      <div class="input">${icon('search')}<input id="dir-filter" type="search" placeholder="查找分类" aria-label="查找分类"></div>
      </div><div id="directory-list"></div>`)
    const list=$('#directory-list'), input=$('#dir-filter')
    input.oninput=()=>{
      const q=input.value.trim().toLowerCase()
      const choices=q?[...byId.values()].filter(b=>(b.name+' '+b.label).toLowerCase().includes(q)):children.get(branch)||[]
      list.innerHTML=(branch&&item.path&&!q?`<button class="dir-row dir-all" data-act="openGenre" data-key="${esc(item.id)}">${iconFor(item)}<span>全部 · ${esc(item.label)}</span></button>`:'')+
        (choices.map(b=>row(b,!!q)).join('')||'<div class="dir-status">未找到分类</div>')
      $('#sheet').scrollTop=0
    }
    input.oninput()
  }
  function up(){
    if(!branch||!$('#directory-list'))return false
    open(byId.get(branch)?.parent||'');return true
  }
  function choose(id,all=false){
    if(!all&&children.has(id))return open(id)
    const item=byId.get(id)
    if(!item?.path)return
    dismiss()
    connect('',false,{category:item.path})
  }
  function resolve(path){
    if(!path)return ''
    const id=pathId(path)
    if(id)return byId.get(id)?.path||path
    // v1.9.3.2 saved slugs. Only migrate exact, unambiguous directory matches.
    const matches=rows.filter(item=>item.path.split('/')[3]?.toLowerCase()===path)
    return matches.length===1?matches[0].path:null
  }
  return {mount,receive,request,up,choose,open,nameOf,artFor,resolve,fromLink}
})()
