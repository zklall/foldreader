const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const script=fs.readFileSync(__dirname+'/../app/src/main/assets/signin.js','utf8')
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try{
    const page=await browser.newPage()
    const origin='https://fixture.invalid'
    await page.route('**/*',route=>route.fulfill({contentType:'text/html',body:'<html><body></body></html>'}))
    const credentials=['reader@example.invalid','only-a-synthetic-value']
    const run=(account=null,site=origin)=>page.evaluate('('+script+')('+JSON.stringify(site)+','+JSON.stringify(account)+')')
    const form='<form action="/login" method="POST"><input type="email" name="email"><input type="password"><button type="submit">Login</button></form>'
    await page.goto(origin+'/login')
    await page.setContent(form)
    await page.evaluate(()=>{
      window.count=0
      document.forms[0].onsubmit=e=>{e.preventDefault();window.count++}
    })
    assert.equal(await run(),'form')
    assert.equal(await run(credentials,'https://other.invalid'),'stop')
    assert.equal(await page.inputValue('input[type=password]'),'')
    assert.equal(await run(credentials),'sent')
    assert.equal(await page.evaluate(()=>window.count),1)
    assert.equal(await run(credentials),'stop')
    assert.equal(await page.evaluate(()=>window.count),1)
    for (const html of [
      form.replace('/login','https://other.invalid/login'),form.replace('POST','GET'),
      form.replace('type="submit"','type="submit" formaction="https://other.invalid/login"'),
      form.replace('/login','/reset'),form.replace('/login','/rpc.php'),
      form.replace('type="email"','type="hidden"'),'<base target="_blank">'+form,
      form.replace('type="password"','type="password" autocomplete="new-password"'),
      form+'<input autocomplete="one-time-code">',form+'<input name="captcha">',
      form.replace('</form>','<input type=password></form>'),form+form
    ]){
      await page.setContent(html)
      assert(['stop','none'].includes(await run(credentials)))
      assert.equal(await page.locator('input[type=password]').first().inputValue(),'')
    }
    await page.setContent(form.replace('/login','/rpc.php').replace('</form>','<input type="hidden" name="action" value="login"></form>'))
    assert.equal(await run(),'form')
    await page.goto(origin+'/s/test')
    await page.setContent('<a href="/login">Login</a>')
    assert.equal(await run(),'guest')
    await page.setContent('<a href="/logout">Logout</a>')
    assert.equal(await run(),'member')
    console.log('Offline sign-in form checks passed')
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
