const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const assets=__dirname+'/../app/src/main/assets/'
const sample=[
  ['海底两万里','〔法〕儒勒·凡尔纳','译林出版社','2017','EPUB','1.8 MB',true],
  ['海底两万里（全译插图版）','儒勒·凡尔纳 著　曾觉之 译','人民文学出版社','2020','PDF','24.6 MB',false],
  ['海底两万里','儒勒·凡尔纳','上海译文出版社','2019','EPUB','1682400',false],
  ['海底两万里：诺第留斯号的奇妙航行与深海探索之旅','儒勒·凡尔纳','海洋出版社','2014','TXT','580 KB',false],
  ['Twenty Thousand Leagues Under the Seas','Jules Verne','Penguin Classics','2018','EPUB','2.1 MB',true]
].map(([title,author,publisher,year,format,size,cover],i)=>({title,author,publisher,year,format,size,cover,language:i===4?'English':'Chinese'}))
const synopsis='海洋深处，究竟藏着怎样的世界？一八六六年，许多船只在海上遇见了一个庞然大物。博物学家阿龙纳斯登上了追寻它的军舰。'
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try {
    const p=await browser.newPage({isMobile:true,hasTouch:true,viewport:{width:390,height:832}})
    p.setDefaultTimeout(6500)
    const errors=[]
    p.on('pageerror',e=>errors.push(e.message))
    await p.route('**/*',r=>{
      const url=new URL(r.request().url())
      if(url.host!=='reader.invalid')return r.abort()
      if(url.pathname.startsWith('/preview/')){
        if(!url.pathname.endsWith('/0'))return r.fulfill({status:404,body:''})
        return r.fulfill({contentType:'image/svg+xml',body:'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 240 340"><rect width="240" height="340" fill="#153852"/><circle cx="96" cy="219" r="92" fill="#3d827d"/><path d="M0 197 Q64 236 122 199 T240 200V340H0" fill="#155264"/><path d="M0 246 Q56 206 124 249 T240 248V340H0" fill="#0e3547"/><text x="120" y="70" text-anchor="middle" fill="#ffedb6" font-size="37" font-family="serif">海底两万里</text><text x="120" y="102" text-anchor="middle" font-size="13" fill="#fff8dd">J U L E S　 V E R N E</text></svg>'})
      }
      return r.fulfill({path:assets+url.pathname.slice(1)})
    })
    await p.addInitScript(data=>{
      window.calls=[]
      window.seq=0
      window.Device={books:()=>'[]',signedIn:()=>true,
        source(q){catalog.searching(++window.seq,q);catalog.results(seq,q==='空'?[]:[...data,...data,...data].map(b=>({...b})))},
        sourceDetails:(id,i)=>calls.push(['detail',id,i]),
        sourceDownload:(id,i)=>calls.push(['file',id,i])}
      window.Update={check(){}}
    },sample)
    const click=s=>p.locator(s).first().click()
    const files=()=>p.evaluate(()=>calls.filter(a=>a[0]==='file'))
    const snap=async name=>{if(process.env.SHOTS)await p.screenshot({path:process.env.SHOTS+'/'+name+'.png'})}
    const detail=async i=>p.evaluate(({i,synopsis})=>catalog.details(seq,i,{pages:'328',isbn:'9780000000000',tags:['科幻小说','冒险','法国文学'],description:synopsis},true),{i,synopsis})
    await p.goto('https://reader.invalid/index.html')
    await click('[data-act=source]')
    await p.fill('#query','海底两万里')
    await p.press('#query','Enter')
    await p.waitForSelector('[data-edition="0"] img')
    await p.waitForSelector('[data-edition="4"] .cover strong')
    assert.equal(await p.locator('[data-edition]').count(),15)
    await snap('results')
    assert.equal(await p.locator('[data-save]').count(),0)
    await click('[data-edition="0"]')
    await detail(0)
    await snap('book')
    assert.deepEqual(await files(),[])
    assert.equal(await p.locator('.synopsis').innerText(),synopsis)
    await p.evaluate(()=>back())
    await click('[data-format=EPUB]')
    assert.equal(await p.locator('[data-edition]').count(),9)
    const scroll=await p.evaluate(()=>document.querySelector('.editions').scrollTop=306)
    await click('[data-edition="5"]')
    await detail(0)
    assert.equal(await p.locator('.synopsis').count(),0)
    await detail(5)
    await p.evaluate(()=>back())
    assert.equal(await p.locator('.editions').evaluate(el=>el.scrollTop),scroll)
    await p.setViewportSize({width:854,height:814})
    await p.evaluate(()=>fold([410,0,430,814]))
    await click('[data-format=""]')
    await detail(0)
    await snap('spread')
    const box=await p.locator('.catalog-list').boundingBox(),pane=await p.locator('.book-info').boundingBox()
    assert.equal(box.width,410);assert.equal(pane.x,430)
    await click('[data-edition="1"]')
    await detail(1)
    await detail(0)
    assert.equal(await p.locator('.edition-hero h2').innerText(),sample[1].title)
    assert.deepEqual(await files(),[])
    await click('[data-save]')
    assert.deepEqual(await files(),[['file',1,1]])
    assert(await p.locator('[data-save]').isDisabled())
    await p.evaluate(()=>catalog.saved(1,1,'a'.repeat(64)))
    assert.equal(await p.locator('[data-save]').innerText(),'打开阅读')
    await p.setViewportSize({width:320,height:640})
    await p.evaluate(()=>fold(null))
    await p.evaluate(()=>back())
    await click('[data-edition="2"]')
    await p.evaluate(()=>catalog.details(seq,2,{description:'<img src=x onerror="alert(1)">'},false))
    assert.equal(await p.locator('.synopsis img').count(),0)
    assert(await p.locator('[data-reload]').isVisible())
    await click('[data-reload]')
    await detail(2)
    assert.deepEqual(await files(),[['file',1,1]])
    await p.evaluate(()=>back())
    await p.fill('.catalog-tools input','空')
    await p.press('.catalog-tools input','Enter')
    assert.equal(await p.locator('.editions .empty p').innerText(),'未找到可阅读的版本')
    await p.evaluate(()=>catalog.results(1,[{title:'stale'}]))
    assert.equal(await p.locator('.edition').count(),0)
    await p.evaluate(()=>back())
    assert(await p.locator('#catalog').isHidden())
    assert.deepEqual(errors,[])
    console.log('Catalog navigation, filters, detail isolation and explicit download passed')
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
