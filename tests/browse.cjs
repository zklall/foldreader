const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const assets=__dirname+'/../app/src/main/assets/'
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try{
    const p=await browser.newPage({isMobile:true,hasTouch:true,viewport:{width:320,height:660}})
    p.setDefaultTimeout(4000)
    const errors=[]
    p.on('pageerror',e=>errors.push(e.message))
    await p.route('**/*',r=>{
      const url=new URL(r.request().url())
      return url.host==='reader.invalid'?r.fulfill({path:assets+url.pathname.slice(1)}):r.abort()
    })
    await p.addInitScript(()=>{
      window.calls=[]
      window.Device={books:()=>'[]',signedIn:()=>true,
        source(q,login,category,order,page,limit,reuse){
          const id=calls.push([q,login,category,order,page,limit,reuse])
          catalog.searching(id,q,category,order,page,limit)
          catalog.results(id-1,[],false)
          catalog.results(id,Array.from({length:limit},(_,i)=>({
            title:'山水集 '+((page-1)*limit+i+1),author:'佚名',format:'EPUB',resolved:!category
          })),page<3)
        },
        sourceDetails(id,i){catalog.details(id,i,{},!calls[id-1][2])}
      }
      window.Update={check(){}}
    })
    const click=s=>p.locator(s).first().click()
    const snap=async name=>{if(process.env.SHOTS)await p.screenshot({path:process.env.SHOTS+'/'+name+'.png'})}
    const last=()=>p.evaluate(()=>calls.at(-1))
    const fits=async()=>assert.ok(await p.locator('.paging').evaluate(el=>el.scrollWidth<=el.clientWidth && el.getBoundingClientRect().bottom<=innerHeight+1))
    const start=async()=>{
      await p.goto('https://reader.invalid/index.html')
      await click('[data-act=source]')
    }
    const search=async text=>{await p.fill('#query',text);await p.press('#query','Enter')}
    const back=()=>click('.catalog-tools [data-return]')
    await start()
    await click('[data-act=allGenres]')
    assert.equal(await p.locator('#sheet [data-act=findGenre]').count(),21)
    await click('#sheet [data-category=科幻]')
    assert.deepEqual(await last(),['',false,'science-fiction','',1,20,false])
    assert.equal(await p.locator('[data-menu=order]').count(),0)
    assert.ok(await p.isDisabled('[data-turn="-1"]'))
    await fits()
    await click('[data-turn="1"]')
    assert.match(await p.textContent('[data-edition="0"]'),/山水集 21/)
    await click('[data-turn="1"]')
    assert.ok(await p.isDisabled('[data-turn="1"]'))
    await click('[data-turn="-1"]')
    assert.deepEqual(await last(),['',false,'science-fiction','',2,20,true])
    for(const count of [10,30,50]){
      await click('[data-menu=limit]')
      await click('[data-value="'+count+'"]')
      assert.deepEqual(await last(),['',false,'science-fiction','',1,count,true])
      assert.equal(await p.locator('[data-edition]').count(),count)
    }
    await click('[data-edition="0"]')
    assert.equal(await p.locator('[data-save]').count(),0)
    await click('[data-editions]')
    assert.equal((await last())[0],'山水集 1')
    await back()
    await search('海底两万里')
    await click('[data-menu=order]')
    await snap('sort')
    await click('[data-value=date]')
    await fits()
    await click('[data-turn="1"]')
    assert.deepEqual(await last(),['海底两万里',false,'','date',2,50,true])
    await p.setViewportSize({width:822,height:716})
    await click('[data-menu=order]')
    await click('[data-value=popular]')
    assert.deepEqual(await last(),['海底两万里',false,'','popular',1,50,false])
    await fits()
    await click('[data-menu=limit]')
    await snap('fold-limit')
    await p.evaluate(()=>catalog.back())
    assert.equal(await p.locator('.catalog-menu').count(),0)
    await back()
    await start()
    assert.deepEqual(await p.locator('.recent-list button').allTextContents(),['海底两万里','山水集 1','科幻'])
    await snap('recent')
    await click('[data-act=repeatSearch][data-index="2"]')
    assert.deepEqual(await last(),['',false,'science-fiction','',1,50,false])
    await back()
    for(let i=1;i<=10;i++){await search('测试'+i);await back()}
    assert.equal(await p.locator('.recent-list button').count(),10)
    await click('[data-act=repeatSearch][data-index="1"]')
    assert.equal((await last())[0],'测试9')
    await back()
    await click('[data-act=clearHistory]')
    assert.equal(await p.inputValue('#query'),'')
    await start()
    assert.ok(await p.isHidden('#recent'))
    assert.deepEqual(errors,[])
    console.log('Native categories, paging, page size, sort, edition fallback and recent searches passed')
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
