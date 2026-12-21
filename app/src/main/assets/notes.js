'use strict'
// Keys are positions in the original book, never pagination-dependent page numbers.
async function readNotes(book){
  if(book.format!=='EPUB')return []
  try{
    const response=await fetch('/'+book.id+'/notes')
    const refs=response.ok?await response.json():[]
    return Array.isArray(refs)?refs:[]
  }catch{ return [] }
}
function appendText(p,line,offset,refs){
  let start=0
  for(const note of refs){
    const at=note.at-offset
    if(at<start||!line.startsWith(note.mark,at))continue
    if(at>start)p.append(line.slice(start,at))
    const button=document.createElement('button')
    button.className='note-ref'
    button.textContent=note.mark.startsWith('[[image')?'注':note.mark
    button.setAttribute('aria-label','脚注 '+button.textContent)
    button.setAttribute('aria-haspopup','dialog')
    button.onclick=e=>{e.stopPropagation();openNote(button,note.text)}
    p.append(button)
    start=at+note.mark.length
  }
  if(start<line.length)p.append(line.slice(start))
}
function closeNote(){
  const dialog=$('#footnote')
  if(!dialog)return false
  dialog.close()
  dialog.remove()
  return true
}
function openNote(button,text){
  closeNote()
  const dialog=document.createElement('dialog')
  dialog.id='footnote'
  dialog.setAttribute('aria-label','脚注')
  dialog.innerHTML='<div class="note-body"></div><button class="icon" aria-label="关闭脚注">'+icon('close')+'</button>'
  dialog.querySelector('.note-body').textContent=text
  dialog.querySelector('button').onclick=closeNote
  dialog.oncancel=e=>{e.preventDefault();closeNote()}
  dialog.onclick=e=>{
    const box=dialog.getBoundingClientRect()
    if(e.clientX<box.left||e.clientX>box.right||e.clientY<box.top||e.clientY>box.bottom)closeNote()
  }
  reader.append(dialog)
  const anchor=button.getBoundingClientRect(), bounds=reader.getBoundingClientRect()
  const x=anchor.left+anchor.width/2
  const mid=bounds.left+bounds.width/2
  const half=spread===2
  const gutter=half?parseFloat(reader.style.getPropertyValue('--gap'))/2:0
  const left=half&&x>=mid?mid+gutter:bounds.left+12
  const right=half&&x<mid?mid-gutter:bounds.right-12
  const above=anchor.top-bounds.top>bounds.bottom-anchor.bottom
  const room=above?anchor.top-bounds.top:bounds.bottom-anchor.bottom
  dialog.style.maxWidth=(right-left)+'px'
  dialog.style.maxHeight=Math.min(room-22,Math.max(130,bounds.height*.35))+'px'
  dialog.showModal()
  const {width,height}=dialog.getBoundingClientRect()
  const start=Math.max(left,Math.min(x-width/2,right-width))
  dialog.style.left=start+'px'
  dialog.style.top=(above?anchor.top-height-11:anchor.bottom+11)+'px'
  dialog.style.setProperty('--tip',Math.max(12,Math.min(width-12,x-start))+'px')
  dialog.classList.toggle('above',above)
}
