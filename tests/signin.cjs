const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const assets=__dirname+'/../app/src/main/assets/'
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try {
    const page=await browser.newPage({viewport:{width:390,height:810},isMobile:true})
    const external=[]
    await page.route('**/*',route=>{
      const u=new URL(route.request().url())
      if(u.origin!=='https://reader.invalid'){external.push(u.origin);return route.abort()}
      return route.fulfill({path:assets+u.pathname.slice(1)})
    })
    await page.addInitScript(()=>{
      window.calls=[]
      window.active=false
      window.Device={
        signedIn:()=>window.active,books:()=>'[]',
        source:(...args)=>window.calls.push(args),
        clearSession:()=>{window.active=false}
      }
      window.Update={check(){}}
    })
    await page.goto('https://reader.invalid/index.html')
    const click=name=>page.locator('[data-act="'+name+'"]:visible').first().click()
    await click('source')
    assert.equal(await page.locator('header button').count(),0)
    await page.click('#remote button')
    await page.fill('#query','   ')
    await page.press('#query','Enter')
    assert.deepEqual(await page.evaluate(()=>calls),[])
    assert.equal(await page.locator('header button').count(),0)
    await click('login')
    assert.deepEqual(await page.evaluate(()=>calls),[['',true,'','',1,20,false,'']])
    assert.equal(await page.locator('input[type=password]').count(),0)
    await page.evaluate(()=>{window.active=true;render()})
    assert.equal(await page.locator('[data-act=login]').innerText(),'已登录')
    assert.deepEqual(await page.locator('header button').evaluateAll(items=>items.map(b=>b.dataset.act)),['logout'])
    await page.fill('#query',' 测试书 ')
    await page.press('#query','Enter')
    assert.deepEqual(await page.evaluate(()=>calls),[['',true,'','',1,20,false,''],['测试书',false,'','',1,20,false,'']])
    await click('logout')
    await click('clear')
    assert.equal(await page.locator('[data-act=login]').innerText(),'登录')
    assert.deepEqual(external,[])
    console.log('Native login bridge, search and logout UI passed')
  } finally {await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
