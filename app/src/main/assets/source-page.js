// Only classify the top-level page. A verification document can carry HTTP 503.
(()=>{
  const title=document.title.trim()
  if(/access denied|拒绝访问|domain for sale|domain expired|domain seized|suspected phishing|phishing warning|钓鱼网站/i.test(title))return 0
  if(/checking your browser|just a moment|security verification|verify you are human|安全验证|正在验证|浏览器检查|请稍候/i.test(title)
    || document.querySelector('#challenge-running,#challenge-form,iframe[src*="challenges.cloudflare.com"],iframe#verification[src*="/diamwall/"]'))return 2
  if(/connection failed|service unavailable/i.test(title))return 0
  return /z[- ]?library/i.test(title)||document.querySelector('z-bookcard,z-search,form[action="/login"] input[type=password],meta[property="og:site_name"][content="Z-Library"]')?1:0
})()
