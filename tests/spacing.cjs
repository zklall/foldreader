const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const assets=__dirname+'/../app/src/main/assets/'
const lines=['天将明。','船到岸了。','　下一天①。','又过一晚。',...Array.from({length:100},(_,i)=>'第'+(i+1)+'次渡河。')]
const text=lines.join('\n')
const refs=[
  {at:text.indexOf('明'),mark:'',glyph:'黎'},
  {at:text.indexOf('下'),gap:2,em:0},
  {at:text.indexOf('①'),mark:'①',text:'农历初一。'},
  {at:text.indexOf('又'),gap:0,em:3},
  ...lines.slice(4).map((line,i)=>({at:text.indexOf(line),gap:i%3?1:6,em:0}))
]
const book={id:'e'.repeat(64),format:'EPUB',title:'夜航',length:text.length,
  chapters:[{name:'夜航',start:0,size:text.length}]}
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try{
    const p=await browser.newPage({isMobile:true,hasTouch:true,viewport:{width:390,height:810}})
    const errors=[]
    p.on('pageerror',e=>errors.push(e.message))
    await p.route('**/*',r=>{
      const url=new URL(r.request().url())
      if(url.host!=='reader.invalid')return r.abort()
      if(url.pathname.endsWith('/notes'))return r.fulfill({json:refs})
      if(url.pathname.endsWith('/part0'))return r.fulfill({body:text})
      return r.fulfill({path:assets+url.pathname.slice(1)})
    })
    await p.addInitScript(b=>{
      window.Device={books:()=>JSON.stringify([b])}
      window.Update={check(){}}
    },book)
    await require('./fonts.cjs')(p)
    await p.goto('https://reader.invalid/index.html')
    await p.evaluate(()=>openBook(books[0]))
    await p.waitForFunction(()=>loaded)
    const paragraphs=p.locator('#flow p')
    assert.equal(await paragraphs.count(),lines.length)
    assert.equal(await paragraphs.first().textContent(),'天将黎明。')
    assert.equal(await paragraphs.nth(2).getAttribute('data-offset'),String(text.indexOf('下')))
    for(const [width,height,pages,leading] of [[390,810,1,2],[822,800,2,1.5],[822,800,1,2.4]]){
      await p.setViewportSize({width,height})
      const result=await p.evaluate(([pages,leading])=>{
        state.lineHeight=leading
        state.widePages=pages
        resizeReader()
        const rects=Array.from(document.querySelectorAll('#flow p'),el=>el.getBoundingClientRect())
        const margins=rects.slice(1,4).map((r,i)=>r.top-rects[i].bottom)
        const columns=new Set(rects.map(r=>Math.round(r.left)))
        return {margins,spread,turns,columns:columns.size,offsets:columnOffsets.length}
      },[pages,leading])
      assert.equal(result.spread,pages)
      assert.equal(result.turns.length,result.columns)
      assert.equal(result.offsets,result.columns)
      assert(result.turns.every((n,i)=>Number.isInteger(n)&&(!i||n>result.turns[i-1])))
      const expected=[.6,.6+2*leading,3]
      expected.forEach((n,i)=>assert(Math.abs(result.margins[i]-19*n)<.1,JSON.stringify(result.margins)))
    }
    await p.locator('.note-ref').click()
    assert.equal(await p.locator('.note-body').textContent(),'农历初一。')
    await p.evaluate(()=>{closeNote();turn(1);bookmark()})
    const saved=await p.evaluate(()=>position)
    assert(saved>0)
    await p.reload()
    await p.evaluate(()=>openBook(books[0]))
    await p.waitForFunction(()=>loaded)
    assert.deepEqual(await p.evaluate(()=>[position,info(current).marks[0].pos]),[saved,saved])
    assert.deepEqual(errors,[])
    console.log('EPUB spacing, column breaks, notes and saved positions passed')
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
