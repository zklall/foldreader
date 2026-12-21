const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const assets=__dirname+'/../app/src/main/assets/'
const line='小船经过白沙洲时，岸边的灯刚刚亮起。船上的人收好了绳索，等着下一班渡船靠岸。'
const text=line.repeat(235)+'渡口[11]。\n'+(line.repeat(3)+'\n').repeat(95)
const book={id:'e'.repeat(64),format:'EPUB',title:'夜航',length:text.length,
  chapters:[{name:'夜航',start:0,size:text.length}]}
const scale=1.5625
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try{
    const p=await browser.newPage({isMobile:true,hasTouch:true,deviceScaleFactor:scale})
    const errors=[]
    p.on('pageerror',e=>errors.push(e.message))
    await p.route('**/*',r=>{
      const url=new URL(r.request().url())
      if(url.host!=='reader.invalid')return r.abort()
      if(url.pathname.endsWith('/notes'))return r.fulfill({json:[{mark:'[11]',at:text.indexOf('[11]'),text:'旧渡口。'}]})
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
    await p.evaluate(()=>setImmersive(true))
    const results=[]
    for(const [name,width,pages,side,order,font] of [
      ['phone',567,1,24,'ltr',20],['wide',1182,1,24,'ltr',20],
      ['narrow-margin',567,1,8,'ltr',19],['wide-margin',567,1,48,'ltr',24],
      ['spread',1182,2,24,'ltr',20],['reverse',1182,2,48,'rtl',19]
    ]){
      // Android can fit a fractional CSS width into an integer number of device pixels.
      await p.setViewportSize({width:Math.ceil(width/scale),height:Math.ceil(1280/scale)})
      const result=await p.evaluate(({width,pages,side,order,font,anchor})=>{
        reader.style.width=width/devicePixelRatio+'px'
        Object.assign(state,{widePages:pages,pageSide:side,pageEdge:60,font})
        info(current).order=order
        fold(pages===2?[580,0,602,1280]:null)
        const viewport=$('#viewport').getBoundingClientRect()
        const noteVisible=()=>{
          const ref=$('.note-ref').getBoundingClientRect()
          return position===anchor&&ref.left>=viewport.left&&ref.right<=viewport.right
        }
        if(position!==0&&!noteVisible())throw Error('Lost reading position after reflow')
        paginate(0)
        const section=$('#flow section')
        const columns=Array.from(section.getClientRects())
        const count=columns.length
        // Check text runs too: a correctly aligned block can still contain overflowing ink.
        const range=document.createRange()
        let overflow=0,drift=0
        for(const paragraph of section.querySelectorAll('p')){
          range.selectNodeContents(paragraph)
          for(const run of range.getClientRects()){
            const x=(run.left+run.right)/2
            const col=columns.find(c=>x>=c.left&&x<=c.right)
            if(!col)throw Error('Text outside all columns')
            overflow=Math.max(overflow,col.left-run.left,run.right-col.right)
          }
        }
        for(let i=0;i<turns.length;i+=spread){
          if(i)turn(1)
          const fragments=section.getClientRects()
          for(let j=0;j<spread&&i+j<count;j++){
            const rect=fragments[i+j]
            const left=(order==='ltr')===(j===0)
            const error=left?rect.left-viewport.left:rect.right-viewport.right
            if(Math.abs(error)>Math.abs(drift))drift=error
          }
        }
        paginate(anchor)
        return {count,indexed:turns.length,drift,overflow,spread,visible:noteVisible(),
          ordered:Array.from(turns).every((v,i)=>!i||v>turns[i-1])}
      },{width,pages,side,order,font,anchor:text.indexOf('[11]')})
      console.log(name,result)
      results.push({name,pages,...result})
      if(process.env.SHOTS){
        await p.screenshot({path:process.env.SHOTS+'/'+name+'.png'})
      }
    }
    assert.deepEqual(errors,[])
    for(const r of results){
      assert.equal(r.spread,r.pages,r.name)
      assert.equal(r.indexed,r.count,r.name)
      assert.ok(r.ordered,r.name)
      assert.ok(r.visible,r.name+' lost note')
      assert.ok(r.overflow<0.5,r.name+' text overflow '+r.overflow)
      assert.ok(Math.abs(r.drift)<0.5,r.name+' misaligned by '+r.drift)
    }
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
