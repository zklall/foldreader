'use strict'
// The directory and illustrations ship together. Only a chosen category
// needs a network request, and its native URL stays independent of the label.
const sourceDirectory=(()=>{
  const byId=new Map(), children=new Map()
  let branch=''
  for(const [id,parent,name,path,art,label=name] of nativeCategories){
    const item={id,parent,name,path,art,label}
    byId.set(id,item)
    if(!children.has(parent))children.set(parent,[])
    children.get(parent).push(item)
  }
  const pathId=path=>path?.match(/^\/category\/([1-9]\d{0,9})(?:\/[^/?#\\]+)?\/?$/)?.[1]
  const iconFor=item=>typeof categoryArt==='undefined'?icon('book'):categoryArt.render(item,byId.get(item.parent))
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
    try{return slug?decodeURIComponent(slug).replaceAll('-',' '):`分类 ${id}`}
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
  function mount(){
    const panel=$('#remote-directory')
    const roots=children.get('')
    panel.innerHTML=`<div class="row heading"><h2>按分类找书</h2><div class="dir-actions">
      ${btn('allGenres','grid','所有分类')}</div></div>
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
    const matches=[...byId.values()].filter(item=>{
      const slug=item.path.split('/')[3]||item.name.replace(/\s+/g,'-')
      return slug.toLowerCase()===path
    })
    return matches.length===1?matches[0].path:null
  }
  return {mount,up,choose,open,nameOf,artFor,resolve,fromLink}
})()
