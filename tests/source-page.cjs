const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const script=fs.readFileSync(__dirname+'/../app/src/main/assets/source-page.js','utf8')
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try{
    const page=await browser.newPage()
    await page.route('**/*',route=>route.abort())
    for(const [title,html,expected] of [
      ['Checking your browser ...','',2],
      ['Just a moment...','',2],
      ['安全验证','',2],
      ['','<form id="challenge-form"></form>',2],
      ['Access Denied | DiamWall','<iframe id="verification" src="/.well-known/diamwall/load/html/unusual.html"></iframe>',0],
      ['Suspected Phishing | Cloudflare','<z-search></z-search>',0],
      ['Z-Library | Connection Failed','',0],
      ['','upstream connect error',0],
      ['','Try again later or contact us',0],
      ['Z-Library','',1],
      ['搜索','<z-bookcard></z-bookcard>',1],
      ['登录','<form action="/login"><input type="password"></form>',1]
    ]){
      await page.setContent('<title>'+title+'</title><body>'+html+'</body>')
      assert.equal(await page.evaluate(script),expected,title||html)
    }
    console.log('12 source page checks passed')
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
