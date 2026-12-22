const {chromium}=require('playwright')
const fs=require('node:fs'),assert=require('node:assert/strict')
const assets=__dirname+'/../app/src/main/assets/'
const shots=process.env.SHOTS
// IDs in the native directory, in display order. Pass a parsed directory JSON
// to exercise an entire archived or on-device snapshot in the same UI.
const roots='1 2 3 4 5 6 7 8 10 311 11 722 12 13 712 794 14 17 18 20 21 22 23 24 25 26 27 28 29 30 31 32 33 34 35 36 37 38 39'.split(' ')
const scifi='573 933 934 828 825 574 575 823 577 826 827 829 822 931 930 824 932'.split(' ')
const names="Arts|Astronomy|Biography & Autobiography|Biology and other natural sciences|Business & Economics|Chemistry|Children's Books|Comics & Graphic Novels|Computers|Cookbooks, Food & Wine|Crime, Thrillers & Mystery|Earth Sciences|Education Studies & Teaching|Engineering|Erotica|Fantasy|Fiction|History|Housekeeping & Leisure|Jurisprudence & Law|Languages|Linguistics|Mathematics|Medicine|Nature, Animals & Pets|Others|Physics|Poetry|Psychology|Reference|Religion & Spirituality|Romance|Science (General)|Science Fiction|Self-Help, Relationships & Lifestyle|Society, Politics & Philosophy|Sports, Hobbies & Games|Technique|Travel|Alternate Realities|Anthologies & Short Stories|Apocalyptic|Cyberpunk|Dystopian Fiction|Fantasy Fiction|High Tech & Hard Sci-Fi|Military Science Fiction|Other Sci-Fi|Space Opera|Space Western|Steampunk|Supernatural Fiction|Time Travel|Urban Fiction|Utopian Fiction|Young Adult".split('|')
const rows=process.argv[2]?JSON.parse(fs.readFileSync(process.argv[2])):[...roots,...scifi].map((id,i)=>({
  name:names[i],id,parent:i<roots.length?'':'34',path:'/category/'+id+(id==='825'?'/Dystopian-Fiction':'')
}))
;(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox']})
  try {
    const p=await browser.newPage({isMobile:true,hasTouch:true})
    const errors=[]
    p.on('pageerror',e=>errors.push(e.message))
    p.on('console',m=>{if(m.type()==='error')errors.push(m.text())})
    await p.route('**/*',r=>{
      const url=new URL(r.request().url())
      return url.host==='reader.invalid'?r.fulfill({path:assets+url.pathname.slice(1)}):r.abort()
    })
    await p.addInitScript(data=>{
      window.Device={books:()=>'[]',signedIn:()=>true,sourceCategories(){sourceDirectory.receive(data)},
        source(q,login,path){window.chosen=path}}
      window.Update={check(){}}
    },rows)
    const shot=async name=>{if(shots)await p.screenshot({path:shots+'/'+name+'.png'})}
    const art=async selector=>p.locator(selector+' .category-art').evaluateAll(nodes=>nodes.map(n=>n.dataset.art))
    const fits=async selector=>assert.ok(await p.locator(selector).evaluateAll(els=>els.every(el=>el.scrollWidth<=el.clientWidth+1)))
    p.setDefaultTimeout(4000)
    for(const width of [320,390,822]){
      await p.setViewportSize({width,height:width===320?660:900})
      await p.goto('https://reader.invalid/index.html')
      await p.click('[data-act=source]')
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
        const svg=categoryArt.render(item,itemById.get(item.parent))
        const node=new DOMParser().parseFromString(svg,'image/svg+xml').documentElement
        if(!node.dataset.art||svg.includes('undefined'))throw Error(item.name)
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
