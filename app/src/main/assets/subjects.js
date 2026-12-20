// Run only on download. Read the open book's public taxonomy without exposing a native bridge.
(() => {
  const labels = new Set()
  const add = value => {
    if (typeof value !== 'string' || value.length > 1200) return
    for (const part of value.split(/[,，;；、|]/)) {
      const label = part.replace(/\s+/g, ' ').trim().replace(/^#/, '')
      if (label && label.length <= 80 && labels.size < 32) labels.add(label)
    }
  }
  const field = value => Array.isArray(value) ? value.forEach(add) : add(value)
  let detail = /\/book\/[^/]+/i.test(location.pathname) ||
    !!document.querySelector('.bookDetailsBox, .book-details, [itemtype$="/Book"]')
  for (const script of document.querySelectorAll('script[type="application/ld+json"]')) {
    try {
      if (script.textContent.length > 250000) continue
      const data = JSON.parse(script.textContent)
      for (const item of [].concat(data['@graph'] || data)) {
        if (![].concat(item['@type']).includes('Book')) continue
        detail = true
        field(item.genre)
        field(item.keywords)
      }
    } catch {}
  }
  if (!detail) return []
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
  return Array.from(labels)
})()
