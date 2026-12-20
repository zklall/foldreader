'use strict'
// Shared 24-unit grid. Every icon-only control gets its name from the button.
const paths={
  gear:'M10 2h4l.6 2.4 2 .9 2.2-1.2 2.1 3.6-2 1.7.3 2.6-.3 2.6 2 1.7-2.1 3.6-2.2-1.2-2 .9L14 22h-4l-.6-2.4-2-.9-2.2 1.2-2.1-3.6 2-1.7-.3-2.6.3-2.6-2-1.7 2.1-3.6 2.2 1.2 2-.9Z M15.4 12a3.4 3.4 0 1 1-6.8 0 3.4 3.4 0 1 1 6.8 0',
  updates:'M20.6 9A9 9 0 0 0 4 7L3 9m0-5v5h5M3.4 15A9 9 0 0 0 20 17l1-2m0 5v-5h-5M12 16V8m-3 3 3-3 3 3',
  shelf:'M3 4h4v16H3ZM10 4v16M14 5l4-1 4 15-4 1zM3 8h4m-4 8h4',
  source:'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0 M16 8l-2.5 5.5L8 16l2.5-5.5Z',
  mark:'M6 4q0-1 1-1h10q1 0 1 1v17l-6-4-6 4Z',
  marks:'M4 7h11v14l-5.5-3L4 21ZM8 3h11v14',
  search:'M17.5 10.5a7 7 0 1 1-14 0 7 7 0 1 1 14 0 M16 16l5 5',
  add:'M5 12h14M12 5v14', minus:'M5 12h14',close:'M6 6l12 12 M18 6L6 18',
  more:'M5 12h.2M12 12h.2M19 12h.2',
  list:'M4 6h2m4 0h10M4 12h2m4 0h10M4 18h2m4 0h10',
  grid:'M4 4h6v6H4z M14 4h6v6h-6z M4 14h6v6H4z M14 14h6v6h-6z',
  book:'M12 6Q8 3 2 4v15q6-1 10 2 4-3 10-2V4q-6-1-10 2v15',
  back:'M15 5l-7 7 7 7',next:'M9 5l7 7-7 7',forward:'M4 12h16m-7-7 7 7-7 7',
  file:'M3 8V5q0-1 1-1h5l3 3h8q1 0 1 1v11H3ZM9 13h6M12 10v6',
  tag:'M3 4h9l9 9-8 8-10-10Z M8 8h.5',
  check:'M4 12l5 5L20 6',download:'M12 3v12m-5-5 5 5 5-5M4 16v4h16v-4',
  filter:'M3 5h18M6 12h12M10 19h4',
  user:'M16 8a4 4 0 1 1-8 0 4 4 0 1 1 8 0 M4.5 21v-1a7.5 5.5 0 0 1 15 0v1',
  web:'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0M3 12h18M12 3q-8 9 0 18 8-9 0-18',
  logout:'M11 4H4v16h7M10 12h11m-4-4 4 4-4 4',
  trash:'M3 6h18M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7m4-7v7',
  pen:'M4 16 16 4q1-1 2 0l2 2q1 1 0 2L8 20l-5 1ZM14 6l4 4',
  text:'M2 19 8 5l6 14m-10-5h8m3 0a3.5 3.5 0 1 1 7 0v5m0-4h-4q-4 .5-2 3.5 3 2 6-1',
  paper:'M6 3h9l4 4v14H6z M15 3v5h4M9 12h7m-7 4h5',
  sun:'M17 12a5 5 0 1 1-10 0 5 5 0 1 1 10 0M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1 1m12 12 1 1M5 19l1-1M18 6l1-1',
  moon:'M21 14A9 9 0 1 1 10 3Q8 16 21 14Z',
  auto:'M10 4Q10 12 2 12Q10 12 10 21Q10 12 18 12Q10 12 10 4ZM18 2v6m-3-3h6m-2 11v5m-2.5-2.5h5',
  planet:'M19.5 12A7.5 7.5 0 1 1 4.5 12a7.5 7.5 0 0 1 15 0 M4.5 12C-6 22 16 15 22 8Q24 4 18 6',
  feather:'M3 21 16 8M6 18Q4 13 10 7Q14 3 21 3Q21 9 18 12H13L15 14Q11 19 6 18Z',
  eye:'M2 12Q12-3 22 12Q12 27 2 12ZM15 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0',
  castle:'M3 21V9l3-5 3 5v4h6V9l3-5 3 5v12H3ZM3 9h6m6 0h6M10 21v-3a2 2 0 0 1 4 0v3',
  time:'M6 3h12m-12 18h12M7 3v3q0 3 5 6-5 3-5 6v3m10-18v3q0 3-5 6 5 3 5 6v3M8 7h8',
  heart:'M12 21 4 13Q-1 6 6 4q4-1 6 3 2-4 6-3 7 2 2 9Z',
  sword:'M3 21l5-5m-4-4 8 8m-6-6L17 3h4v4L10 18M2 19l3 3',
  scroll:'M6 3h12q4 0 3 5h-4M6 3q2 0 2 3v12q0 3-3 3h11q2 0 2-3V6q0-3 1-3M6 3q-3 0-3 5v10q0 3 2 3M11 8h4m-4 4h4',
  leaf:'M4 20Q8 11 16 9M6 16Q2 3 21 4Q19 23 6 16Z',
  mountain:'M2 19 9 7l4 7 3-4 6 9ZM16 5a2 2 0 1 1-4 0 2 2 0 1 1 4 0',
  mask:'M4 4Q12 7 20 4V11Q20 18 12 21Q4 18 4 11ZM7 10l3 1m4 0 3-1M9 15q3 3 6 0',
  news:'M5 17V4h16v14q0 2-2 2H5q-3 0-3-3V9h3M9 8h8M9 12h3m3 0h2M9 16h8',
  star:'M12 3l2.8 5.7 6.2.9-4.5 4.4 1.1 6.2-5.6-3-5.6 3 1.1-6.2L3 9.6l6.2-.9Z'
}
const genreIcon={
  '':'grid',自动分类:'auto',科幻:'planet',侦探小说:'search',严肃文学:'feather',悬疑惊悚:'eye',
  奇幻:'castle',历史小说:'time',言情小说:'heart',武侠:'sword',古典文学:'scroll',散文随笔:'leaf',
  诗歌:'mountain',戏剧:'mask',传记回忆录:'user',纪实文学:'news',儿童文学:'star'
}
function icon(name){
  return `<svg aria-hidden="true" viewBox="0 0 24 24" class="i ${name}"><path d="${paths[name]}"/></svg>`
}
function btn(act,pic,label,cls=''){
  return `<button class="icon ${cls}" data-act="${act}" aria-label="${label}" title="${label}">${icon(pic)}</button>`
}
