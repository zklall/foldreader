// Serve only the locally prepared official font. A checkout without it exercises fallback.
const fs=require('node:fs')
const path=__dirname+'/../app/build/generated/readerFonts/misans.woff2'
module.exports=async page=>{
  const available=fs.existsSync(path)
  await page.route('https://reader.invalid/misans.woff2',r=>available
    ?r.fulfill({path,contentType:'font/woff2'}):r.fulfill({status:404,body:''}))
  return available
}
