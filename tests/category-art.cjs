const {chromium}=require('playwright')
const fs=require('node:fs'),assert=require('node:assert/strict')
const assets=(process.env.READER_ASSETS||__dirname+'/../app/src/main/assets')+'/'
const shots=process.env.SHOTS
// Optional independent snapshot from the Android parser.
const original=process.argv[2]?JSON.parse(fs.readFileSync(process.argv[2])):null
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try {
    const p=await browser.newPage({isMobile:true,hasTouch:true})
    const errors=[]
    p.on('pageerror',e=>errors.push(e.message))
    p.on('console',m=>{if(m.type()==='error')errors.push(m.text())})
    await p.route('**/*',r=>{
      const url=new URL(r.request().url())
      if(url.host==='reader.invalid' && (/^\/[a-z]+\.(js|css|html|svg)$/.test(url.pathname)||url.pathname==='/misans.woff2'))
        return r.fulfill({path:assets+url.pathname.slice(1)})
      errors.push(url.href)
      return r.abort()
    })
    await p.addInitScript(()=>{
      window.Device={books:()=>'[]',signedIn:()=>true,sourceCategories(){throw Error("Unexpected category sync")},
        source(q,login,path){window.chosen=path}}
      window.Update={check(){}}
    })
    const shot=async name=>{if(shots)await p.screenshot({path:shots+'/'+name+'.png'})}
    const art=async selector=>p.locator(selector+' .category-art').evaluateAll(nodes=>nodes.map(n=>n.dataset.art))
    const fits=async selector=>assert.ok(await p.locator(selector).evaluateAll(els=>els.every(el=>el.scrollWidth<=el.clientWidth+1)))
    p.setDefaultTimeout(4000)
    let rows
    for(const width of [320,390,822]){
      await p.setViewportSize({width,height:width===320?660:900})
      await p.goto('https://reader.invalid/index.html')
      await p.click('[data-act=source]')
      rows=await p.evaluate(()=>nativeCategories.map(([id,parent,name,path,art,label=name])=>({id,parent,name,path,art,label})))
      assert.equal(rows.length,843)
      assert.equal(new Set(rows.map(r=>r.id)).size,843)
      if(original)assert.deepEqual(rows.map(({id,parent,name,path})=>({id,parent,name,path})),original.map(({id,parent,name,path})=>({id,parent,name,path})))
      assert.equal(await p.locator('[data-act=refreshDirectory],.dir-wait').count(),0)
      assert.equal(await p.evaluate(()=>window.chosen),undefined)
      await fits('.genre-tile')
      const front=await art('.genre-tile')
      assert.equal(new Set(front).size,6)
      await shot('categories-'+width)
      await p.click('[data-act=allGenres]')
      const keys=await art('.dir-row')
      assert.equal(keys.length,39)
      assert.equal(new Set(keys).size,39)
      assert.deepEqual(keys.slice(0,6),front)
      assert.equal(await p.locator('#directory-list [data-key="825"]').count(),0)
      await fits('.dir-row')
      await p.click('#directory-list [data-key="11"]')
      const detective='#directory-list [data-key="205"]'
      assert.equal(await p.locator(detective).innerText(),'侦探小说与犯罪小说')
      await fits('.dir-row')
      await shot('mystery-'+width)
      for(const term of ['侦探小说','Detective & Crime Fiction']){
        await p.fill('#dir-filter',term)
        assert.equal((await p.locator(detective).textContent()).trim(),'犯罪、惊悚与悬疑 · 侦探小说与犯罪小说')
      }
      await p.click('[data-act=upDirectory]')
      await p.click('#directory-list [data-key="34"]')
      const sub=await art('.dir-row')
      assert.equal(sub[0],'orbit')
      assert.equal(sub.length,18)
      assert.equal(new Set(sub).size,18)
      await shot('scifi-'+width)
      await p.fill('#dir-filter','反乌托邦')
      assert.deepEqual(await art('.dir-row'),['eclipse'])
      await p.click('#directory-list [data-key="825"]')
      assert.equal(await p.evaluate(()=>window.chosen),rows.find(r=>r.id==='825').path)
      await p.evaluate(()=>{rememberSearch('',window.chosen);drawHistory()})
      assert.deepEqual(await art('.recent-list'),['eclipse'])
    }
    const count=await p.evaluate(rows=>{
      const itemById=new Map(rows.map(item=>[item.id,item]))
      const siblings=new Map()
      for(const item of rows){
        if(!/[一-鿿]/.test(item.label)||sourceDirectory.nameOf(item.path)!==item.label)throw Error('Missing Chinese label for '+item.name)
        if(item.parent&&!itemById.has(item.parent))throw Error('Missing parent for '+item.name)
        if(!categoryArt.has(item.art))throw Error('Missing painting for '+item.name)
        const svg=sourceDirectory.artFor(item.path)
        const node=new DOMParser().parseFromString(svg,'image/svg+xml').documentElement
        if(node.dataset.art!==item.art||svg.includes('undefined'))throw Error(item.name)
        const key=item.parent+'/'+node.dataset.art
        if(siblings.has(key))throw Error('Repeated illustration: '+item.name+' / '+siblings.get(key))
        siblings.set(key,item.name)
        document.body.append(document.importNode(node,true))
      }
      return rows.length
    },rows)
    if(shots){
      await p.setViewportSize({width:800,height:1120})
      await p.evaluate(rows=>{
        document.body.innerHTML='<section id="proof"></section>'
        const proof=document.querySelector('#proof')
        proof.style='display:grid;grid-template-columns:repeat(6,1fr);padding:16px;gap:10px 0;background:var(--paper);font:14px var(--serif);text-align:center'
        for(const item of [...rows.filter(x=>!x.parent),...rows.filter(x=>x.parent==='34')]){
          const div=document.createElement('div')
          div.innerHTML=sourceDirectory.artFor(item.path)
          div.querySelector('svg').style='display:block;width:76px;height:76px;margin:auto'
          div.append(sourceDirectory.nameOf(item.path))
          proof.append(div)
        }
      },rows)
      await p.locator('#proof').screenshot({path:shots+'/gallery.png'})
    }
    assert.deepEqual(errors,[])
    console.log('PASS',count,'entries, 39 top-level icons, 17 sci-fi subcategories, selection and history at 320/390/822')
  } finally {await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
