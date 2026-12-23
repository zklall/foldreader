'use strict'

// A separate top layer keeps both columns and their text offsets untouched.
function closeIllustration(){
  const dialog=$('#illustration')
  if(!dialog)return false
  dialog.close()
  dialog.remove()
  if(dialog.restoreTools)setImmersive(false)
  return true
}

function openIllustration(source){
  if(!source.naturalWidth||!source.naturalHeight)return
  const dialog=document.createElement('dialog')
  dialog.id='illustration'
  dialog.setAttribute('aria-label','查看插图，轻点退出')
  const image=new Image()
  image.src=source.src
  image.alt='插图'
  image.draggable=false
  dialog.append(image)
  dialog.restoreTools=!reader.classList.contains('quiet')
  if(dialog.restoreTools)setImmersive(true)
  reader.append(dialog)
  dialog.showModal()

  const fingers=new Map()
  let zoom=1,x=0,y=0,start,dragged=false
  let width,height,fit
  const limit=(n,edge)=>Math.max(-edge,Math.min(edge,n))
  function paint(){
    const scale=fit*zoom
    x=limit(x,Math.max(0,(source.naturalWidth*scale-width)/2))
    y=limit(y,Math.max(0,(source.naturalHeight*scale-height)/2))
    image.style.transform='translate('+x+'px,'+y+'px) scale('+zoom+')'
  }
  function gesture(){
    const [a,b=a]=fingers.values()
    const box=dialog.getBoundingClientRect()
    return {cx:(a.clientX+b.clientX-width)/2-box.left,cy:(a.clientY+b.clientY-height)/2-box.top,
      gap:Math.max(1,Math.hypot(a.clientX-b.clientX,a.clientY-b.clientY))}
  }
  function rebase(){
    if(fingers.size)start={...gesture(),zoom,x,y}
  }
  // A fold or rotation changes the fitted image size, never the book position.
  const observer=new ResizeObserver(fitImage)
  function fitImage(){
    width=dialog.clientWidth
    height=dialog.clientHeight
    if(!width||!height)return
    const next=Math.min(width/source.naturalWidth,height/source.naturalHeight)
    if(fit){x*=next/fit;y*=next/fit}
    fit=next
    paint()
    rebase()
  }
  fitImage()
  observer.observe(dialog)
  dialog.onclose=()=>observer.disconnect()
  dialog.onpointerdown=e=>{
    if(e.button!==0)return
    dialog.setPointerCapture(e.pointerId)
    fingers.set(e.pointerId,e)
    dragged=fingers.size>1
    rebase()
  }
  dialog.onpointermove=e=>{
    if(!fingers.has(e.pointerId))return
    fingers.set(e.pointerId,e)
    const {cx,cy,gap}=gesture()
    if(!dragged&&Math.hypot(cx-start.cx,cy-start.cy)<6)return
    dragged=true
    zoom=Math.max(1,Math.min(8,start.zoom*gap/start.gap))
    // Keep the same point of the picture under the moving pinch midpoint.
    x=cx-(start.cx-start.x)*zoom/start.zoom
    y=cy-(start.cy-start.y)*zoom/start.zoom
    paint()
  }
  dialog.onpointerup=dialog.onpointercancel=dialog.onlostpointercapture=e=>{
    if(fingers.delete(e.pointerId))rebase()
  }
  dialog.oncontextmenu=e=>e.preventDefault()
  dialog.oncancel=e=>{e.preventDefault();closeIllustration()}
  // Handle the tap on touchend itself. WebView may suppress the synthetic
  // click just after a pinch, or send it through to the page after closing.
  dialog.ontouchend=e=>{
    e.preventDefault()
    if(!e.touches.length&&!dragged)closeIllustration()
  }
  dialog.onclick=e=>{
    e.stopPropagation()
    if(!fingers.size&&(!dragged||e.detail===0))closeIllustration()
  }
}
