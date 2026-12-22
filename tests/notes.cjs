const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const assets=__dirname+'/../app/src/main/assets/'
const picture='\n[[image0]]\n'
const story='夜渡\n第一处‘’，第二处‘'+picture+'’，原本留空‘’。\n船离开北岸时，雨刚停。艄公①撑着一支竹篙，顺着潮水往下游去。\n'+
  '夜色渐浓，渡口的灯一盏接一盏亮了起来。水面泛着粼粼的光。'.repeat(16)+
  '小船已过白沙洲[2]。画有一叶'+picture+'，'+'岸边的芦苇随风起伏，远处传来汽笛声。'.repeat(300)
const notes=[
  {mark:'①',at:story.indexOf('①'),text:'艄公，指掌舵或驾驶船只的人。'},
  {mark:'[2]',at:story.indexOf('[2]'),text:'<img src=x>白沙洲，江中的沙洲。'.repeat(50)}
]
const glyphs=[
  {at:story.indexOf('’'),mark:'',glyph:'姦'},
  {at:story.indexOf(picture),mark:picture,glyph:'姦'},
  {at:story.lastIndexOf(picture),mark:picture,glyph:'',image:'image0'}
]
const book={id:'a'.repeat(64),title:'夜航',format:'EPUB',length:story.length,chapters:[{name:'夜渡',start:0,size:story.length}]}
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try{
    const p=await browser.newPage({viewport:{width:390,height:810},hasTouch:true,isMobile:true})
    p.setDefaultTimeout(5000)
    const errors=[]
    p.on('pageerror',e=>errors.push(e.message))
    await p.route('**/*',r=>{
      const url=new URL(r.request().url())
      if(url.host!=='reader.invalid')return r.abort()
      if(url.pathname.endsWith('/notes'))return r.fulfill({json:[...notes,...glyphs]})
      if(url.pathname.endsWith('/image0'))return r.fulfill({path:assets+'boat.svg'})
      if(url.pathname.endsWith('/part0'))return r.fulfill({body:story})
      return r.fulfill({path:assets+url.pathname.slice(1)})
    })
    await p.addInitScript(b=>{
      window.Device={books:()=>JSON.stringify([b])}
      window.Update={check(){}}
    },book)
    const click=act=>p.locator('[data-act="'+act+'"]:visible').first().click()
    const snap=async name=>{
      if(process.env.SHOTS)await p.screenshot({path:process.env.SHOTS+'/'+name+'.png'})
    }
    const open=async()=>{
      await click('open')
      await p.waitForFunction(()=>loaded)
      await p.touchscreen.tap(195,390)
    }
    const snapshot=()=>p.evaluate(()=>[position,page,turns,reader.className,localStorage.library])
    const tapRef=async i=>{
      const rect=await p.locator('.note-ref').nth(i).boundingBox()
      assert(rect.x>0&&rect.x+rect.width<p.viewportSize().width)
      await p.touchscreen.tap(rect.x+rect.width/2,rect.y+rect.height/2)
      await p.locator('#footnote').waitFor()
      assert.equal(await p.locator('.note-body').textContent(),notes[i].text)
      assert.equal(await p.locator('#footnote img').count(),0)
    }
    await require('./fonts.cjs')(p)
    await p.goto('https://reader.invalid/index.html')
    await open()
    await click('lock')
    const ref=await p.locator('.note-ref').first().boundingBox()
    await p.touchscreen.tap(ref.x+ref.width/2,ref.y+ref.height/2)
    assert.equal(await p.locator('#footnote').count(),0)
    assert(await p.evaluate(()=>locked()))
    await click('unlock')
    await p.evaluate(()=>load(0))
    await click('immersive')
    assert.equal(await p.locator('#flow p').nth(1).textContent(),'第一处‘姦’，第二处‘姦’，原本留空‘’。')
    assert.equal(await p.locator('#flow p').nth(2).getAttribute('data-offset'),String(story.indexOf('船离开')))
    const image=p.locator('#flow .inline-glyph')
    assert.equal(await image.count(),1)
    assert.equal(await image.evaluate(i=>i.getBoundingClientRect().width),19)
    assert.equal(await p.locator('#flow .note-ref').count(),2)
    const first=await snapshot()
    await tapRef(0)
    await snap('note')
    await p.touchscreen.tap(360,680)
    assert.equal(await p.locator('#footnote').count(),0)
    assert.deepEqual(await snapshot(),first)
    await p.evaluate(()=>back())
    await click('settings')
    const client=await p.context().newCDPSession(p)
    const drag=async(input,from,to)=>{
      const {x,y,width,height}=await input.boundingBox()
      assert(height>=44)
      const send=(type,fraction)=>client.send('Input.dispatchTouchEvent',{type,
        touchPoints:fraction==null?[]:[{x:x+width*fraction,y:y+height/2,id:1}]})
      await send('touchStart',from)
      await send('touchMove',(from+to)/2)
      await send('touchMove',to)
      await send('touchEnd')
    }
    await snap('spacing')
    const leading=p.locator('[data-space=lineHeight]')
    await drag(leading,.5,.99)
    assert.equal(await leading.inputValue(),'2.6')
    await drag(leading,.95,.01)
    assert.equal(await leading.inputValue(),'1.4')
    assert.equal(await p.locator('.spacing output').first().innerText(),'1.4')
    for(const [key,value] of [['lineHeight',2.2],['pageSide',34],['pageEdge',42]]){
      await p.locator('[data-space='+key+']').evaluate((el,n)=>{
        el.value=n
        el.dispatchEvent(new Event('input'))
        el.dispatchEvent(new Event('change'))
      },value)
    }
    await click('dismiss')
    await click('immersive')
    const viewport=await p.locator('#viewport').boundingBox()
    assert.deepEqual([viewport.x,viewport.y,viewport.width,viewport.height],[34,42,322,726])
    assert.equal(await p.locator('#flow').evaluate(el=>getComputedStyle(el).lineHeight),'41.8px')
    await snap('margins')
    await p.evaluate(()=>back())
    await click('next')
    const resume=await p.evaluate(()=>[position,page,info(current).percent,info(current).marks])
    assert(resume[0]>0)
    assert.deepEqual(resume[3],[])
    await p.reload()
    await open()
    assert.deepEqual(await p.evaluate(()=>[position,page,info(current).percent,info(current).marks]),resume)
    assert.deepEqual(await p.evaluate(()=>[state.lineHeight,state.pageSide,state.pageEdge]),[2.2,34,42])
    await click('leave')
    await open()
    assert.deepEqual(await p.evaluate(()=>[position,page,info(current).percent,info(current).marks]),resume)
    await p.setViewportSize({width:822,height:800})
    await p.evaluate(()=>fold([402,0,420,800]))
    await click('settings')
    await p.click('[data-theme=night][data-act]')
    await click('settings')
    await snap('nightSpacing')
    await click('dismiss')
    await click('toc')
    await snap('nightSeek')
    await drag(p.locator('#seek'),.05,.75)
    await p.waitForFunction(()=>loaded&&position>current.length*.7&&position<current.length*.8)
    await p.evaluate(n=>load(n),notes[1].at)
    const before=await snapshot()
    await tapRef(1)
    const dialog=await p.locator('#footnote').boundingBox()
    assert(dialog.x+dialog.width<=402||dialog.x>=420)
    assert(dialog.height<=282)
    assert(await p.locator('.note-body').evaluate(el=>el.scrollHeight>el.clientHeight))
    await snap('longNote')
    const swipe=async(type,y)=>client.send('Input.dispatchTouchEvent',{type,
      touchPoints:y?[{id:1,x:dialog.x+80,y:dialog.y+y}]:[]})
    await swipe('touchStart',210)
    await swipe('touchMove',165)
    await swipe('touchMove',70)
    await swipe('touchEnd')
    await p.waitForFunction(()=>document.querySelector('.note-body').scrollTop>0)
    assert.deepEqual(await snapshot(),before)
    await p.evaluate(()=>back())
    assert.equal(await p.locator('#footnote').count(),0)
    assert.deepEqual(await snapshot(),before)
    await tapRef(1)
    await p.locator('#footnote button').click()
    assert.deepEqual(await snapshot(),before)
    assert(await p.evaluate(()=>turns.length>10&&turns.every((n,i)=>!i||n>turns[i-1])))
    assert.deepEqual(errors,[])
    console.log('Footnotes, popup dismissal, safe rendering, spacing, folding and unbookmarked resume passed')
  } finally {await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
