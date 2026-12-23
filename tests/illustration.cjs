const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const fs=require('fs')
const assets=__dirname+'/../app/src/main/assets/'
// Pass an imported book directory and an image key to replay a real EPUB locally.
const [, ,dir,key='image0']=process.argv
const read=name=>fs.readFileSync(dir+'/'+name,'utf8')
const sample='渡口\n'+('渡船已到。岸边的灯次第亮起。'.repeat(60))+'\n[[image0]]\n渡口平面图\n'+'水面很静。'.repeat(280)
const book=dir?JSON.parse(read('info')):{id:'b'.repeat(64),format:'EPUB',title:'夜航',
  length:sample.length,chapters:[{start:0,size:sample.length,name:'渡口'}]}
const notes=dir?JSON.parse(read('annotations-v3')):[]
const parts=book.chapters.map((c,i)=>dir?read('part'+i):sample)
const at=parts.join('').indexOf('[['+key+']]')
assert(at>=0)
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try{
    const phone={width:390,height:810},wide={width:822,height:800}
    const p=await browser.newPage({viewport:phone,isMobile:true,hasTouch:true})
    p.setDefaultTimeout(4500)
    const errors=[]
    p.on('pageerror',e=>errors.push(e.message))
    await p.route('**/*',r=>{
      const u=new URL(r.request().url())
      if(u.host!=='reader.invalid')return r.abort()
      if(u.pathname.endsWith('/notes'))return r.fulfill({json:notes})
      const match=u.pathname.match(/\/(part|image)(\d+)$/)
      if(match){
        if(match[1]==='part')return r.fulfill({body:parts[+match[2]]})
        return r.fulfill(dir?{path:dir+'/image'+match[2],contentType:'image/jpeg'}:
          {contentType:'image/svg+xml',body:'<svg xmlns="http://www.w3.org/2000/svg" width="1000" height="1200"><circle cx="500" cy="550" r="440"/></svg>'})
      }
      if(u.pathname.startsWith('/'+book.id+'/'))return r.fulfill({status:404,body:''})
      return r.fulfill({path:assets+u.pathname.slice(1)})
    })
    await require('./fonts.cjs')(p)
    await p.addInitScript(b=>{
      window.Device={books:()=>JSON.stringify([b]),readerMode:(...a)=>window.mode=a}
      window.Update={check(){}}
    },book)
    await p.goto('https://reader.invalid/index.html')
    await p.evaluate(pos=>openBook(books[0],pos),at)
    await p.waitForFunction(()=>loaded)
    const client=await p.context().newCDPSession(p)
    const touch=(type,...points)=>client.send('Input.dispatchTouchEvent',{type,
      touchPoints:points.map(([x,y],id)=>({x,y,id}))})
    const img=p.locator('#flow img[src$="/'+key+'"]')
    const snap=async name=>{
      if(process.env.SHOTS)await p.screenshot({path:process.env.SHOTS+'/'+name+'.png'})
    }
    const frame=()=>p.evaluate(()=>[position,page,turns,spread,fontSize(),mode,reader.className,
      localStorage.library,$('#flow').style.transform,
      [...document.querySelectorAll('#flow p')].map(e=>{const r=e.getBoundingClientRect();return [r.x,r.y,r.width,r.height]})])
    const transform=()=>p.locator('#illustration img').evaluate(el=>{
      const m=new DOMMatrixReadOnly(getComputedStyle(el).transform)
      return [m.a,m.e,m.f]
    })
    const open=async()=>{
      await img.evaluate(i=>i.decode())
      const r=await img.boundingBox()
      await p.touchscreen.tap(r.x+r.width/2,r.y+r.height/2)
      const viewer=p.locator('#illustration')
      await viewer.waitFor()
      await viewer.locator('img').evaluate(i=>i.decode())
      assert.equal(await viewer.locator('img').evaluate(i=>i.src),await img.evaluate(i=>i.src))
      assert.deepEqual(await viewer.boundingBox(),{x:0,y:0,...p.viewportSize()})
      assert.deepEqual(await transform(),[1,0,0])
    }
    const zoom=async(x,y)=>{
      await touch('touchStart',[x-30,y],[x+30,y])
      await touch('touchMove',[x-55,y],[x+55,y])
      await touch('touchMove',[x-90,y],[x+90,y])
      await touch('touchEnd')
      assert(Math.abs((await transform())[0]-3)<.01)
      await touch('touchStart',[x,y])
      await touch('touchMove',[x-40,y+25])
      await touch('touchMove',[x-80,y+65])
      await touch('touchEnd')
      const [scale,dx,dy]=await transform()
      assert(Math.abs(scale-3)<.01&&Math.abs(dx+80)<1&&Math.abs(dy-65)<1)
    }
    await p.evaluate(()=>bookmark())
    if(process.env.SHOTS)await p.locator('#toast').waitFor({state:'hidden'})
    for(const [viewport,pages,name] of [[phone,1,'phone'],[wide,2,'spread'],[wide,1,'single']]){
      await p.setViewportSize(viewport)
      await p.evaluate(n=>{state.widePages=n;resizeReader()},pages)
      const before=await frame()
      assert.equal(before[3],pages)
      await snap(name)
      await open()
      await snap(name+'-full')
      await zoom(viewport.width/2,viewport.height/2)
      if(viewport===wide){
        await touch('touchStart',[170,500])
        await touch('touchMove',[300,420])
        await touch('touchMove',[480,350])
        await touch('touchEnd')
      }
      await snap(name+'-detail')
      await p.touchscreen.tap(45,80)
      await p.locator('#illustration').waitFor({state:'detached'})
      assert.deepEqual(await frame(),before)
      console.log(name,'pinch, drag, dismiss and page geometry passed')
    }
    await p.evaluate(()=>{state.widePages=2;resizeReader();setImmersive(false)})
    const shown=await frame()
    await open()
    assert.deepEqual(await p.evaluate(()=>mode),[true,true])
    await p.evaluate(()=>back())
    assert.deepEqual(await frame(),shown)
    await p.evaluate(()=>setImmersive(true))
    await open()
    await zoom(wide.width/2,wide.height/2)
    await p.setViewportSize(phone)
    await p.waitForFunction(()=>spread===1)
    await p.touchscreen.tap(160,240)
    assert.deepEqual(await p.evaluate(()=>[position,info(current).position,info(current).marks[0].pos]),[at,at,at])
    await p.evaluate(()=>setImmersive(true,true))
    await img.tap()
    assert.equal(await p.locator('#illustration').count(),0)
    assert(await p.evaluate(()=>locked()))
    assert.deepEqual(errors,[])
    console.log('Back, toolbars, folding, saved position and immersion lock passed')
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
