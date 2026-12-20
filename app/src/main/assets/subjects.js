// Executed in the source WebView at download time. No native JavaScript bridge.
(downloadId = '') => {
  const covers = new Set()
  const candidate = value => {
    if(typeof value !== 'string' || !value.trim() || /^(null|undefined|#)$/i.test(value.trim()) || value.length > 2048 || covers.size >= 4)return
    try{
      const url = new URL(value,document.baseURI)
      if(url.protocol !== 'https:' || url.username || url.password || url.port)return
      if(/(?:no[-_]?(?:cover|image)|placeholder|default[-_]?(?:cover|book)|cover[-_]?(?:default|missing|not[-_]?available)|book[-_]?stub|\b(?:logo|blank|spacer|favicon|avatar)\b|\.svg$)/i.test(url.pathname))return
      url.hash=''
      covers.add(url.href)
    }catch{}
  }
  const images = root => {
    const selectors = [
      'z-cover','img[itemprop="image"]','[itemprop="image"][content]',
      '.book-cover img','.bookCover img','img.cover','.cover img',
      'img#cover','img#img-cover','img[slot="cover"]','img.coverImage','img.book-cover'
    ]
    for(const el of root.querySelectorAll(selectors.join(','))){
      if(root===document && el.closest('aside,nav,footer,.recommendations,z-bookcard,.related-books'))continue
      for(const attr of ['data-original','data-src','data-cover','content'])candidate(el.getAttribute(attr))
      if(el.localName==='z-cover')candidate(el.getAttribute('cover'))
      candidate(el.currentSrc)
      candidate(el.getAttribute('src'))
      candidate(el.shadowRoot?.querySelector('img')?.currentSrc)
    }
  }
  const result = () => ({subjects:[...labels], covers:[...covers]})
  const labels = new Set()
  const add = value => {
    if (typeof value !== 'string' || value.length > 1200) return
    for (const part of value.split(/[,，;；、|]/)) {
      const label = part.replace(/\s+/g, ' ').trim().replace(/^#/, '')
      if (label && label.length <= 80 && labels.size < 32) labels.add(label)
    }
  }
  const field = value => Array.isArray(value) ? value.forEach(add) : add(value)
  const pageId = location.pathname.match(/\/book\/(\d+)(?:\/|$)/i)?.[1]
  // Never use the first search result for a different download.
  if(downloadId && pageId && pageId!==downloadId)return result()
  let detail = !!pageId || !!document.querySelector('.bookDetailsBox, .book-details')
  if(!detail && document.querySelector('z-bookcard,.resItemBox')){
    if(downloadId)for(const card of document.querySelectorAll('z-bookcard,.resItemBox')){
      const id = card.getAttribute('book-id') || card.getAttribute('data-book-id') ||
        (card.getAttribute('href') || card.querySelector('a[href*="/book/"]')?.getAttribute('href') || '').match(/\/book\/(\d+)(?:\/|$)/)?.[1]
      if(id===downloadId){
        images(card)
        candidate(card.getAttribute('cover'))
        break
      }
    }
    return result()
  }
  const structured = []
  const schemaBooks=document.querySelectorAll('[itemtype$="/Book"]')
  if(schemaBooks.length===1)detail=true
  for (const script of document.querySelectorAll('script[type="application/ld+json"]')) {
    try {
      if (script.textContent.length > 250000) continue
      const data = JSON.parse(script.textContent)
      for (const item of [].concat(data['@graph'] || data)) {
        if (![].concat(item['@type']).includes('Book')) continue
        const id = typeof item.url==='string' && item.url.match(/\/book\/(\d+)(?:\/|$)/)?.[1]
        if(id && (pageId||downloadId) && id!==(pageId||downloadId))continue
        detail = true
        for(const img of [].concat(item.image || [])){
          structured.push(typeof img==='string'?img:img?.contentUrl || img?.url)
        }
        field(item.genre)
        field(item.keywords)
      }
    } catch {}
  }
  if (!detail) return result()
  images(document)
  structured.forEach(candidate)
  for(const el of document.querySelectorAll('meta[property="og:image"],meta[name="twitter:image"],link[rel="image_src"]'))
    candidate(el.content || el.href)
  if(!covers.size){
    const links=[...document.querySelectorAll('img[src*="/covers/"],img[data-src*="/covers/"]')]
      .filter(el=>!el.closest('aside,nav,footer,.recommendations,z-bookcard,.related-books'))
    if(links.length===1)candidate(links[0].getAttribute('data-src') || links[0].src)
  }
  const properties = [
    '.property_categories .property_value', '.property_category .property_value',
    '.property_tags .property_value', '.bookTags', '.book-tags', '#bookTags',
    '.book-categories', '[itemprop="genre"]', '[itemprop="keywords"]',
    '[slot="categories"]', '[slot="tags"]', 'z-book-tags'
  ].join(',')
  for (const el of document.querySelectorAll(properties)) {
    if (el.closest('aside, nav, footer, .recommendations, z-bookcard')) continue
    const links = el.querySelectorAll('a, [rel="tag"], .tag')
    if (links.length) links.forEach(link => add(link.textContent))
    else add(el.getAttribute('content') || el.textContent)
  }
  for (const link of document.querySelectorAll('a[rel="tag"], a[href*="/category/"], a[href*="/tags/"], a[href*="/tag/"], meta[property="book:tag"]')) {
    if (!link.closest('aside, nav, footer, header, .recommendations, z-bookcard'))
      add(link.getAttribute('content') || link.textContent)
  }
  return result()
}
