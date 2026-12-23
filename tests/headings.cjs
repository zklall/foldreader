const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const assets=__dirname+'/../app/src/main/assets/'
const dir=process.argv[2]
const titles=['第十章','第十一章','第十二章']
const parts=titles.map((title,i)=>dir?fs.readFileSync(dir+'/part'+i,'utf8'):
  title+'\n船到北岸的时候，雨刚好停了。\n岸边的芦苇随风起伏。')
let length=0
const chapters=parts.map((part,i)=>{
  const start=length
  length+=part.length
  return {start,size:part.length,name:i<2?titles[i]:'目录名'}
})
const book=dir?JSON.parse(fs.readFileSync(dir+'/info','utf8')):
  {id:'e'.repeat(64),format:'EPUB',title:'夜航',length,chapters}
const sizes=[1.3,1.375,1.66667],weights=[400,700,800]
const refs=dir?JSON.parse(fs.readFileSync(dir+'/annotations-v3','utf8')):
  chapters.map(({start},i)=>({at:start,heading:i===1?1:2,scale:sizes[i],weight:weights[i],
    align:'center',leading:i===2?1.5:1.4,above:i?1:8,below:i?1:2}))
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try{
    const p=await browser.newPage({isMobile:true,hasTouch:true,viewport:{width:390,height:810}})
    const errors=[]
    p.on('pageerror',e=>errors.push(e.message))
    await p.route('**/*',r=>{
      const u=new URL(r.request().url())
      if(u.host!=='reader.invalid')return r.abort()
      if(u.pathname.endsWith('/notes'))return r.fulfill({json:refs})
      const m=u.pathname.match(/\/part(\d+)$/)
      if(m)return r.fulfill({body:parts[+m[1]]})
      return r.fulfill({path:assets+u.pathname.slice(1)})
    })
    await require('./fonts.cjs')(p)
    await p.addInitScript(b=>{
      window.Device={books:()=>JSON.stringify([b])}
      window.Update={check(){}}
    },book)
    await p.goto('https://reader.invalid/index.html')
    await p.evaluate(()=>openBook(books[0]))
    await p.waitForFunction(()=>loaded)
    assert.deepEqual(await p.locator('#flow [role=heading]').allTextContents(),titles)
    assert.equal(await p.locator('#flow h2').count(),0)
    for(const [width,height,pages,font] of [[390,810,1,19],[822,800,2,19],[822,800,1,26],[320,600,1,32]]){
      await p.setViewportSize({width,height})
      const view=await p.evaluate(([pages,font])=>{
        state.widePages=pages
        state.font=font
        resizeReader()
        return {spread,turns,columns:columnOffsets.length,items:[...document.querySelectorAll('#flow [role=heading]')].map(p=>{
          const style=getComputedStyle(p),r=p.getBoundingClientRect()
          const first=p.nextElementSibling.getClientRects()[0]
          return {scale:parseFloat(style.fontSize)/font,weight:+style.fontWeight,align:style.textAlign,
            indent:style.textIndent,top:parseFloat(style.paddingTop),gap:first.top-r.bottom,
            at:+p.dataset.offset,orphan:Math.abs(first.left-r.left)>1}
        })}
      },[pages,font])
      assert.equal(view.spread,pages)
      assert.equal(view.turns.length,view.columns)
      assert(view.turns.every((n,i)=>Number.isInteger(n)&&(!i||n>view.turns[i-1])))
      view.items.forEach((item,i)=>{
        assert.equal(item.at,chapters[i].start)
        assert(Math.abs(item.scale-sizes[i])<.001)
        assert.equal(item.weight,weights[i])
        assert.equal(item.indent,'0px')
        assert.equal(item.align,'center')
        assert.equal(item.orphan,false,JSON.stringify(item))
        assert(Math.abs(item.top-Math.min(height*.3,font*sizes[i]*(i?1:8)))<.1)
        assert(Math.abs(item.gap-Math.min(height*.2,font*sizes[i]*(i?1:2)))<.1)
      })
      if(process.env.SHOTS)await p.screenshot({path:process.env.SHOTS+'/heading-'+width+'-'+pages+'.png'})
    }
    await p.evaluate(n=>load(n),chapters[2].start)
    await p.evaluate(()=>bookmark())
    await p.reload()
    await p.evaluate(()=>openBook(books[0]))
    await p.waitForFunction(()=>loaded)
    assert.deepEqual(await p.evaluate(()=>[position,info(current).marks[0].pos]),[chapters[2].start,chapters[2].start])
    assert.deepEqual(errors,[])
    console.log('Chapter heading styles, single/spread pagination and bookmark restoration passed')
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
