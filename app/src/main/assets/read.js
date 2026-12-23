'use strict'
const reader=$('#reader')
let bookNotes,current,position,hinge=null,canSpread=false,spread=1,group,turns=[],page=0,request=0,loaded=false
let columnOffsets=[]
const isPdf=()=>current.format==='PDF'
const reversed=()=>info(current).order==='rtl'
const paired=index=>index-index%spread
const physicalTurn=step=>turn(reversed()?-step:step)
function fold(rect){
  hinge=rect?.map(x=>Math.round(x/devicePixelRatio))
  catalog.layout(hinge)
  if(current)resizeReader()
}
// Android reports physical pixels. Keep cutouts separate from the temporary
// system bars so changing their visibility never changes the page rectangle.
let cutTop=0,cutBottom=0
function readerInsets(top,bottom,upper,lower){
  const px=n=>Math.ceil(n/devicePixelRatio)
  document.body.style.setProperty('--system-top',px(top)+'px')
  document.body.style.setProperty('--system-bottom',px(bottom)+'px')
  if(cutTop===px(upper)&&cutBottom===px(lower))return
  cutTop=px(upper);cutBottom=px(lower)
  reader.style.setProperty('--cut-top',cutTop+'px')
  reader.style.setProperty('--cut-bottom',cutBottom+'px')
  if(current)resizeReader()
}
const locked=()=>reader.classList.contains('locked')
function setImmersive(enabled,lock=false){
  reader.classList.toggle('locked',lock)
  reader.classList.toggle('quiet',enabled)
  Device.readerMode?.(!!current&&!isPdf(),enabled)
}
function applyPaper(){
  reader.dataset.theme=current&&state.theme||'paper'
  // Use the same CSS paper swatch for the native safe area around the WebView.
  const paper=getComputedStyle(reader).getPropertyValue('--paper').trim()
  Device.readerPaper?.(parseInt(paper.slice(1),16),!!current)
}
function closeBook(){
  closeIllustration();closeNote();bookNotes=null
  request++;current=null;loaded=false;dismiss()
  applyPaper()
  setImmersive(false)
  reader.innerHTML='';reader.hidden=true
  document.body.classList.remove('reading')
  render()
}
function openBook(b,pos){
  closeIllustration();closeNote();bookNotes=readNotes(b)
  current=b;loaded=false;dismiss()
  reader.classList.toggle('reflow',!isPdf())
  applyPaper()
  setImmersive(true)
  position=pos??info(b).position??0
  reader.hidden=false
  document.body.classList.add('reading')
  reader.innerHTML=`<div class="row top">${btn('leave','back','返回')}
    <span class="name">${esc(b.title)}</span>
    <button id="stats" data-act="toc" aria-label="阅读进度"></button>
    ${btn('immersive','fullscreen','沉浸阅读')}
    ${btn('lock','lock','锁定沉浸阅读')}
    ${btn('settings','text','阅读设置')}
    ${btn('bookmark','mark','添加书签')}</div>
    <div id="viewport"><div id="flow"></div></div>
    ${btn('unlock','lock','解锁并显示工具栏')}
    <div class="row controls">${btn('toc','list','目录和进度')}
    ${btn('prev','back','上一页')}<button id="folios" data-act="toc" aria-label="跳转页码"></button>${btn('next','next','下一页')}
    ${btn('marks','marks','本书书签')}</div>`
  bindGestures(reader)
  load(position)
}
// Only paginate with the final font. A late font swap would invalidate column offsets.
let fontReady,hasMiSans=false
function loadTypeface(){
  if(!fontReady){
    const face=new FontFace('MiSans','url("/misans.woff2") format("woff2")')
    fontReady=face.load().then(font=>{
      document.fonts.add(font)
      hasMiSans=true
    }).catch(()=>{hasMiSans=false})
  }
  return fontReady
}
const typeface=()=>hasMiSans&&state.typeface!=='serif'?'misans':'serif'
function fontOptions(){
  if(!hasMiSans)return ''
  return `<div class="duo order faces" role="group" aria-label="正文字体">
    <button data-act="typeface" data-face="misans" aria-pressed="${typeface()==='misans'}">小米 MiSans</button>
    <button data-act="typeface" data-face="serif" aria-pressed="${typeface()==='serif'}">宋体</button>
  </div>`
}
const fontSize=()=>state.font||19
function changeFont(value){
  const font=Math.max(14,Math.min(32,Math.round(value)))
  if(font===fontSize())return
  state.font=font
  const output=$('#pt')
  if(output)output.textContent=font
  // Use the current text offset even when the new page starts elsewhere.
  reader.style.setProperty('--font',font+'px')
  if(loaded)paginate(position)
  else save()
}
function bindGestures(pane){
  const readingArea=target=>target===reader||target.closest('#viewport')
  let touch,pinch
  const distance=([a,b])=>Math.hypot(a.clientX-b.clientX,a.clientY-b.clientY)
  pane.ontouchstart=e=>{
    if(!readingArea(e.target)){
      touch=pinch=null
      return
    }
    if(e.touches.length===1){
      touch=e.touches[0]
      return
    }
    touch=null
    if(isPdf())return
    e.preventDefault()
    pinch=e.touches.length===2?{
      start:distance(e.touches),font:fontSize(),last:-Infinity
    }:null
  }
  pane.ontouchmove=e=>{
    if(!pinch||e.touches.length!==2)return
    e.preventDefault()
    // A fixed travel per step keeps small initial finger gaps from causing huge jumps.
    pinch.value=pinch.font+(distance(e.touches)-pinch.start)/14
    if(e.timeStamp-pinch.last>=80){
      pinch.last=e.timeStamp
      changeFont(pinch.value)
    }
  }
  pane.ontouchcancel=()=>{touch=pinch=null}
  pane.ontouchend=e=>{
    if(pinch){
      e.preventDefault()
      if(pinch.value!=null)changeFont(pinch.value)
      pinch=null
      return
    }
    if(!touch||visualViewport.scale>1.05)return
    const end=e.changedTouches[0],x=end.clientX-touch.clientX,y=end.clientY-touch.clientY
    touch=null
    if(Math.abs(x)>45&&Math.abs(x)>Math.abs(y)){e.preventDefault();physicalTurn(x<0?1:-1)}
  }
  pane.onclick=e=>{
    if(!readingArea(e.target)||!getSelection().isCollapsed||visualViewport.scale>1.05)return
    if(!locked()&&e.target.matches('#flow .illustration'))return openIllustration(e.target)
    const bounds=pane.getBoundingClientRect()
    const x=(e.clientX-bounds.left)/bounds.width
    if(locked())physicalTurn(x<.5?-1:1)
    else if(x<.33||x>.67)physicalTurn(x<.33?-1:1)
    else setImmersive(!reader.classList.contains('quiet'))
  }
}
function updateLayoutOptions(){
  const options=$('#sheet .page-layout')
  if(!options)return
  options.hidden=!canSpread
  for(const button of options.querySelectorAll('button')){
    button.setAttribute('aria-pressed',String(+button.dataset.pages===spread))
  }
}
const defaultEdge=16
const spacing=[
  ['lineHeight','行距',1.4,2.6,.1,2],
  ['pageSide','左右页边距',8,48,2,24],
  ['pageEdge','上下页边距',8,80,2,defaultEdge]
]
function inkSlider(attributes){
  return `<span class="ink-slider"><input type="range" ${attributes}></span>`
}
function bindSlider(input){
  const paint=()=>{
    const fraction=(input.valueAsNumber-input.min)/(input.max-input.min||1)
    input.parentElement.style.setProperty('--ratio',fraction)
  }
  paint()
  input.addEventListener('input',paint)
}
function spacingControls(){
  return spacing.map(([key,label,min,max,step,fallback])=>{
    if(key==='lineHeight'&&isPdf())return ''
    const value=state[key]??fallback
    return `<label class="spacing">${label}
      ${inkSlider(`aria-label="${label}" data-space="${key}" min="${min}" max="${max}" step="${step}" value="${value}"`)}
      <output>${value}</output></label>`
  }).join('')
}
function bindSpacing(){
  for(const input of document.querySelectorAll('#sheet [data-space]')){
    bindSlider(input)
    const output=input.closest('.spacing').querySelector('output')
    input.oninput=()=>{
      output.textContent=input.value
      state[input.dataset.space]=input.valueAsNumber
      if(loaded&&!isPdf())resizeReader()
      else size()
    }
    input.onchange=()=>save()
  }
}
function size(){
  const w=innerWidth,h=innerHeight
  const vertical=hinge&&hinge[3]-hinge[1]>h*.55
  const horizontal=hinge&&hinge[2]-hinge[0]>w*.55
  const side=state.pageSide??24
  const edge=Math.min(state.pageEdge??defaultEdge,Math.floor((horizontal?hinge[1]:h)*.12))
  const gap=(vertical?hinge[2]-hinge[0]:0)+2*side
  reader.style.setProperty('--side',side+'px')
  reader.style.setProperty('--page-top',Math.max(edge,cutTop)+'px')
  reader.style.setProperty('--page-bottom',Math.max(edge,horizontal?0:cutBottom)+'px')
  reader.classList.toggle('upper-pane',!!horizontal)
  reader.style.setProperty('--leading',state.lineHeight??2)
  canSpread=(vertical||w>=620)&&!horizontal&&w>=480
  spread=canSpread&&state.widePages!==1?2:1
  updateLayoutOptions()
  let left=0,right=0
  if(vertical&&spread===2){
    const offset=Math.round(hinge[0]+hinge[2]-w)
    left=Math.max(offset,0);right=Math.max(-offset,0)
  }
  reader.style.left=left+'px';reader.style.right=right+'px'
  reader.style.bottom=horizontal?Math.max(0,h-hinge[1])+'px':'0'
  reader.style.setProperty('--gap',gap+'px')
  reader.style.setProperty('--font',fontSize()+'px')
  reader.dataset.face=typeface()
  reader.classList.toggle('spread',spread===2)
  reader.classList.toggle('reverse',reversed())
  const controls=reader.querySelector('.controls')
  for(const action of ['prev','next']){
    const button=controls.querySelector('[data-act='+action+']')
    const left=(action==='prev')!==reversed()
    button.style.order=left?1:3
    button.innerHTML=icon(left?'back':'next')
  }
}
function chapterIndex(offset){
  return current.chapters.findLastIndex ? current.chapters.findLastIndex(c=>c.start<=offset)
    : Math.max(0,current.chapters.filter(c=>c.start<=offset).length-1)
}
function groups(chapters){
  const result=[]
  for(const c of chapters){
    let g=result[result.length-1]
    if(!g||g.size+c.size>24000){
      g={start:c.start,size:0,parts:[],number:result.length+1}
      result.push(g)
    }
    g.parts.push(c);g.size+=c.size
  }
  return result
}
// Use the same paragraph node and source coordinates as ordinary lines so that
// headings participate in pagination and bookmarks without inserting extra text.
function chapterHeading(p,h){
  p.className='chapter-heading'
  p.setAttribute('role','heading')
  p.setAttribute('aria-level',h.heading)
  p.style.fontSize=h.scale+'em'
  p.style.fontWeight=h.weight
  p.style.textAlign=h.align
  p.style.lineHeight=h.leading
  p.style.setProperty('--above',h.above+'em')
  p.style.setProperty('--below',h.below+'em')
}
async function load(pos,fromEnd=false){
  const version=++request
  loaded=false;size()
  const flow=$('#flow'),b=current
  flow.innerHTML='';flow.style.transform=''
  flow.className=isPdf()?'pdf':''
  if(isPdf()){loaded=true;return display(pos)}
  const list=groups(b.chapters)
  group=list.find(g=>pos>=g.start&&pos<g.start+g.size)||list[0]
  try{
    const [annotations]=await Promise.all([bookNotes,loadTypeface()])
    if(request!==version)return
    reader.dataset.face=typeface()
    let next=0
    const before=end=>next<annotations.length&&annotations[next].at-(annotations[next].after?1:0)<end
    while(before(group.start))next++
    for(const part of group.parts){
      const i=b.chapters.indexOf(part)
      const r=await fetch(`/${b.id}/part${i}`)
      if(!r.ok)throw Error()
      const raw=await r.text()
      if(request!==version)return
      const firstRef=next
      while(before(part.start+part.size))next++
      const {text,notes,source,gaps,headings}=restoreGlyphs(raw,part.start,annotations.slice(firstRef,next))
      let cursor=0
      const section=document.createElement('section')
      const hasHeading=headings.has(source(part.start+text.length-text.trimStart().length))
      if(!hasHeading&&part.name!==b.chapters[i-1]?.name&&part.name!==b.title&&!text.startsWith(part.name)){
        const title=document.createElement('h2')
        title.textContent=part.name
        section.append(title)
      }
      let offset=part.start
      for(const line of text.split('\n')){
        const p=document.createElement('p')
        const first=cursor
        while(cursor<notes.length&&notes[cursor].at<offset+line.length)cursor++
        if(first!==cursor){
          // Imported images occupy a separate line. Keep a linked note icon next to its text.
          const previous=section.lastElementChild
          const inline=notes[first].mark.startsWith('[[image')&&previous?.matches('p')&&previous.textContent
          appendText(inline?previous:p,line.trim(),offset+line.length-line.trimStart().length,notes.slice(first,cursor))
        }else if(/^\[\[image\d+\]\]$/.test(line)){
          const img=document.createElement('img')
          img.className='illustration'
          img.alt='插图'
          img.draggable=false
          img.src=`/${b.id}/${line.slice(2,-2)}`
          p.append(img)
        } else p.textContent=line.trim()
        if(p.textContent||p.firstChild){
          const start=offset+line.length-line.trimStart().length
          const at=source(start)
          p.dataset.offset=at
          const heading=headings.get(at)
          if(heading)chapterHeading(p,heading)
          const gap=gaps.get(at)
          if(gap && section.querySelector('p')){
            // Collapsible margins disappear at a column break. No spacer nodes or empty pages.
            const lines=Math.min(6,Math.max(0,Number(gap.gap)||0))
            const em=Math.min(12,Math.max(0,Number(gap.em)||0))
            p.style.marginTop='min(30vh, max(var(--above,0em), '+em+'em, calc(.6em + '+lines+'em * var(--leading))))'
          }
          p.sourceAt=index=>source(start+index)
          section.append(p)
        }
        offset+=line.length+1
      }
      flow.append(section)
    }
    loaded=true
    paginate(fromEnd?group.start+group.size-1:pos)
  }catch(e){
    if(request===version){closeBook();notify('无法读取本地文件，请重新导入')}
  }
}
// Index actual line breaks after layout. Bookmarks store text offsets, never viewport page numbers.
function paginate(pos){
  const flow=$('#flow')
  flow.style.transform=''
  const box=flow.getBoundingClientRect()
  const range=document.createRange()
  // Reverse the column progression only. The text inside each page stays horizontal.
  const rtl=reversed()
  const distance=rect=>rtl?box.right-rect.right:rect.left-box.left
  // Each section starts a new column. Use its actual fragments for both indexing
  // and translation: clientWidth rounds away fractions that accumulate on every turn.
  columnOffsets=[]
  for(const section of flow.querySelectorAll('section')){
    for(const rect of section.getClientRects())columnOffsets.push(distance(rect))
  }
  const column=rect=>{
    const x=distance(rect)+1
    let lo=0,hi=columnOffsets.length
    while(lo+1<hi){
      const mid=(lo+hi)>>1
      if(columnOffsets[mid]<=x)lo=mid
      else hi=mid
    }
    return lo
  }
  turns=[group.start]
  for(const p of flow.querySelectorAll('p')){
    const start=+p.dataset.offset
    const rects=p.getClientRects()
    if(!rects.length)continue
    const first=column(rects[0]),last=column(rects[rects.length-1])
    if(first>=turns.length)turns[first]=start
    if(last<=first||!p.textContent)continue
    // A note button splits the paragraph into several text nodes. Keep the binary
    // search in source order, including references in the middle of long paragraphs.
    const runs=[]
    let length=0
    for(const child of p.childNodes){
      if(child.nodeName==='IMG'){
        runs.push({node:child,start:length++,image:true})
        continue
      }
      const node=child.nodeType===Node.TEXT_NODE?child:child.firstChild
      if(!node?.length)continue
      runs.push({node,start:length})
      length+=node.length
    }
    for(let col=first+1;col<=last;col++){
      let lo=0,hi=length
      while(lo<hi){
        const mid=(lo+hi)>>1
        const run=runs.find(r=>mid<r.start+(r.image?1:r.node.length))
        const index=mid-run.start
        if(run.image)range.selectNode(run.node)
        else{range.setStart(run.node,index);range.setEnd(run.node,index+1)}
        if(column(range.getBoundingClientRect())<col)lo=mid+1
        else hi=mid
      }
      turns[col]=p.sourceAt(lo)
    }
  }
  page=paired(Math.max(0,turns.filter(x=>x<=pos).length-1))
  display(pos)
}
function display(pos){
  position=pos
  const flow=$('#flow'),data=info(current)
  let end,percentRead
  if(isPdf()){
    page=paired(pos);end=Math.min(page+spread,current.pages)
    flow.innerHTML=''
    for(let i=page;i<end;i++){
      const image=document.createElement('img')
      image.src=`/${current.id}/page${i}`
      image.alt=`第 ${i+1} 页`
      image.onerror=()=>notify('无法渲染此页')
      flow.append(image)
    }
    percentRead=Math.floor(end/current.pages*100)
  }else{
    flow.style.transform=`translateX(${(reversed()?1:-1)*(columnOffsets[page]??0)}px)`
    end=turns[page+spread]??(group.start+group.size)
    percentRead=Math.floor(end/current.length*100)
  }
  const pages=isPdf()?current.pages:turns.length
  const section=!isPdf()&&group.size<current.length?`第 ${group.number} 段 · `:''
  $('#folios').innerHTML=Array.from({length:spread},(_,n)=>{
    const number=page+n+1
    return number>pages?'<span></span>':`<span>${section}${number} / ${pages}</span>`
  }).join('')
  Object.assign(data,{position,percent:percentRead,read:Date.now()})
  save()
  const mark=reader.querySelector('.mark')
  mark.classList.toggle('on',data.marks.some(m=>m.pos===pos))
  mark.parentElement.title=mark.classList.contains('on')?'取消书签':'添加书签'
  mark.parentElement.setAttribute('aria-label',mark.parentElement.title)
  mark.parentElement.setAttribute('aria-pressed',String(mark.classList.contains('on')))
  $('#stats').textContent=percentRead+'%'
  reader.querySelector('[data-act=prev]').disabled=page===0&&(isPdf()||group.start===0)
  reader.querySelector('[data-act=next]').disabled=end===(isPdf()?current.pages:current.length)
}
function turn(direction){
  if(!loaded)return
  const target=page+direction*spread
  if(isPdf()){
    if(target<current.pages)display(Math.max(0,target))
  }else if(target<0){
    if(group.start>0)load(group.start-1,true)
  }else if(target>=turns.length){
    const end=group.start+group.size
    if(end<current.length)load(end)
  }else{page=target;display(turns[page])}
}
function resizeReader(){
  if(!current)return
  closeNote()
  size()
  if(!loaded)return
  if(isPdf())display(position)
  else paginate(position)
}
window.addEventListener('resize',resizeReader)
function bookmark(){
  if(!loaded)return
  const entries=info(current).marks
  const i=entries.findIndex(x=>x.pos===position)
  if(i!==-1){entries.splice(i,1);notify('已移除书签')}
  else{
    let label=isPdf()?`第 ${position+1} 页`:current.chapters[chapterIndex(position)].name
    entries.unshift({pos:position,label,percent:percent(current),time:Date.now()})
    notify('已添加书签')
  }
  display(position)
}
function marks(local){
  const all=(local?[current]:books).flatMap(b=>info(b).marks.map(m=>({m,b}))).sort((a,b)=>b.m.time-a.m.time)
  const html=all.map(({m,b})=>`<div class="row entry" data-id="${b.id}" data-pos="${m.pos}">
    <button data-act="jump">${local?icon('mark'):cover(b)}
      <div class="meta"><h3>${esc(local?m.label:b.title)}</h3>${local?'':`<small>${esc(m.label)}</small>`}</div>
      <span class="amount">${m.percent}%</span>
    </button>
    ${btn('unmark','trash','移除书签')}</div>`).join('')||
    `<div class="empty">${icon('mark')}<p>还没有书签</p></div>`
  if(local)modal('本书书签',html)
  else $('#view').innerHTML=html
}
function readerEvent(act,el,b){
  switch(act){
    case 'leave':return closeBook()
    case 'immersive':return setImmersive(true)
    case 'lock':return setImmersive(true,true)
    case 'unlock':return setImmersive(false)
    case 'prev':return turn(-1)
    case 'next':return turn(1)
    case 'bookmark':return bookmark()
    case 'marks':return marks(true)
    case 'jump':return openBook(b||current,+el.closest('[data-pos]').dataset.pos)
    case 'unmark':
      info(b).marks=info(b).marks.filter(m=>m.pos!==+el.closest('[data-pos]').dataset.pos)
      save();if(current)display(position)
      return marks(!!current)
    case 'toc':{
      const max=(isPdf()?current.pages:current.length)-1
      modal(isPdf()?'进度':'目录',inkSlider(`min="0" max="${max}" value="${position}" aria-label="阅读进度" id="seek"`)+
        (isPdf()?`<p class="details">${position+1} / ${current.pages}</p>`:current.chapters.map((c,i)=>current.chapters[i-1]?.name===c.name?'':`<button data-act="jump" data-pos="${c.start}" class="choice">${esc(c.name)}${icon('next')}</button>`).join('')))
      bindSlider($('#seek'))
      $('#seek').onchange=e=>{dismiss();load(+e.target.value)}
      return
    }
    case 'settings':
      modal('阅读设置',`${isPdf()?'':`${fontOptions()}<div class="font-size row"><span>字号</span>
          ${btn('smaller','minus','减小字号')}<output id="pt">${fontSize()}</output>${btn('larger','add','增大字号')}</div>`}
        ${spacingControls()}
        <div class="themes">${[['paper','原纸','paper'],['warm','暖纸','sun'],['night','夜间','moon']].map(
          ([theme,label,pic])=>`<button data-act="theme" data-theme="${theme}" aria-pressed="${(state.theme||'paper')===theme}">${icon(pic)}${label}</button>`).join('')}</div>
        <div class="duo order page-layout" role="group" aria-label="页面布局">
          <button data-act="layout" data-pages="1">${icon('paper')}单页</button>
          <button data-act="layout" data-pages="2">${icon('book')}双页</button>
        </div>
        <h3>翻页方向</h3>
        <div class="duo order">
          <button data-act="order" data-order="ltr" aria-pressed="${!reversed()}"><span>1 ${icon('forward')} 2</span>从左到右</button>
          <button data-act="order" data-order="rtl" aria-pressed="${reversed()}"><span>2 ${icon('forward')} 1</span>从右到左</button>
        </div>`)
      bindSpacing()
      return updateLayoutOptions()
    case 'typeface':
      if(isPdf()||!hasMiSans)return
      state.typeface=el.dataset.face
      save();dismiss();return resizeReader()
    case 'layout':
      if(!canSpread)return
      state.widePages=+el.dataset.pages
      save();dismiss();return resizeReader()
    case 'order':
      info(current).order=el.dataset.order
      save();resizeReader();dismiss()
      return
    case 'smaller':case 'larger':
      return changeFont(fontSize()+(act==='larger'?1:-1))
    case 'theme':state.theme=el.dataset.theme;save();dismiss();return applyPaper()
  }
}
