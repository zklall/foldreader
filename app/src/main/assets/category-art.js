'use strict'
// Paint only. These rules never add categories or decide where a tap goes.
const categoryArt=(()=>{
  const pine='#225c50', lake='#346682', tea='#915e35', plum='#914758', indigo='#484e77', moss='#586934'
  const ink='#203735', red='#bb4c34', paper='#fffaf0'
  const brush=(d,c=ink,a=1)=>`<path d="${d}" fill="${c}" opacity="${a}" fill-rule="evenodd"/>`
  const glaze=d=>brush(d,'currentColor',.76)
  const line=(d,w=1.6,c=ink)=>`<path d="${d}" fill="none" stroke="${c}" stroke-width="${w}" stroke-linecap="round" stroke-linejoin="round"/>`
  const dot=(x,y,r,c=red)=>`<circle cx="${x}" cy="${y}" r="${r}" fill="${c}"/>`
  const turn=(a,s)=>`<g transform="rotate(${a} 32 32)">${s}</g>`
  const birds=brush('M9 20q4-2 7 1 1-4 7-5-5 3-6 7-4-3-8-3M20 14q2-1 4 0l4-3-4 5Z')
  const waves=glaze('M5 48q17-2 34 0l-14 1zm21 4q18-2 33-1l-21 2zm-12 3 15-1-3 2z')
  const hills=glaze('M4 45l11-9 3 1 9-12 4 4 4-2 15 16-22-5-9 4z')
  const roof=brush('M7 28q17-1 24-13l1-6 2 7q9 11 23 11l-6 5-12-2-22 2zM22 27l9-2 10 1-9-5z')
  const motifs=[]
  function add(key,tint,match,art){motifs.push({key,tint,match,art})}

  // Narrative and the arts
  add('eclipse',indigo,/dystopi|anti utopi|反乌托邦|反烏托邦/,
    dot(39,23,11)+glaze('M13 44V28h4V16l5 4v19h5V24h4v20zm28-2V26h6v9h6v9Z')+
    brush('M6 48l6-5V33h7v8h5V30h6v14h3l2-18 2-16 3 21v10h5V30h4v9h4l5 7-16-1-5 1 9 9-16-8z')+
    line('M37 28v10m-20-2v2m10-5v4',1,paper))
  add('orbit',indigo,/science fiction|sci fi|科幻|科学幻想|科學幻想/,
    dot(32,32,15,'currentColor')+brush('M17 32q11-2 24-12-7 10-24 16zm5 10q17-4 25-13-2 19-21 17z',ink,.75)+
    turn(-27,line('M17 27C-3 28-5 39 32 39S68 28 47 27',3.6,paper)+line('M17 27C-3 28-5 39 32 39S68 28 47 27',1.9))+
    dot(18,13,3)+brush('M45 8l1 5 5 1-5 1-1 5-1-5-5-1 5-1Z',red))
  add('tower',plum,/fantasy|myth|magic|奇幻|玄幻|神话|神話|魔法/,
    dot(44,20,8)+hills+brush('M12 49l11-7 1-5-8-2 10-5v-4l-7-1q10-4 12-10l1-9 2 10 11 8-7 2v4l11 5-8 2v5l12 6-20-2zM28 39v5h3v-5zm6-12v5h2v-5zm1 12v5h3v-5z')+waves)
  add('sword',lake,/wuxia|martial|adventure|武侠|武俠|冒险|冒險|武术/,
    turn(36,glaze('M27 12l5-6 5 7-2 27h-7z')+brush('M32 6l-1 32-13-2 4 5h7l1 14h4l1-14h8l3-5-12 2z')+
    line('M30 45l4-2m-4 6 4-2',1.2,paper)+brush('M32 54q9-9 18-8l-8 5 1-2Z',red)))
  add('lens',tea,/detective|crime|myster|noir|侦探|偵探|悬疑|懸疑|犯罪|推理/,
    glaze('M12 29q6-16 25-11-12 0-16 18Z')+line('M41 37l12 13',5)+
    brush('M44 26a17 17 0 1 1-17-16q16 0 17 16M40 26a13 14 0 1 0-26 0q1 13 14 13t12-13')+dot(29,28,3))
  add('night',indigo,/horror|thrill|suspense|惊悚|驚悚|恐怖/,
    glaze('M46 14A20 20 0 1 0 50 45Q24 48 24 27q1-14 22-13')+brush('M6 34Q32 6 58 31q-25 25-52 3m5 0Q32 49 53 31q-19-14-42 3')+dot(33,32,7)+dot(35,30,2,paper))
  add('plum',plum,/romance|love stor|爱情|言情|戀愛|浪漫/,
    brush('M8 54l17-21-1-17 3 6 1 10 12-9 12-14-8 13 12-2-20 8-15 16-2 8-1-5zM17 44l-4-16 3 4 3 10z')+
    [ [39,22,1],[23,17,.72],[17,36,.66],[49,32,.55] ].map(([x,y,s])=>`<g transform="translate(${x} ${y}) scale(${s})">`+
    glaze('M-2-3C-9-16 8-13 4-4 15-9 14 5 5 3 13 12 0 14 0 5-5 15-14 5-5 2-16 1-10-10-2-3')+dot(0,0,2.2,paper)+'</g>').join('')+dot(55,16,2)+dot(30,35,2.5))
  add('kite',lake,/children|young adult|juvenile|kids|少儿|儿童|兒童|青少年|童书|童話|童话/,
    line('M36 32q0 16-13 16T8 55',1.4)+glaze('M10 27l21-17 22 6-15 27z')+
    brush('M10 27l23-5-2-12 22 6-20 6 5 21z')+line('M32 10l6 33M11 27l41-11',1.1,paper)+brush('M22 43l4 5 6-1-2 6-5-4-5 1zM39 42l4 12-7-5z',red))
  add('panels',lake,/comic|graphic novel|manga|漫画|漫畫|绘本|繪本/,
    glaze('M9 18l42-7 4 31-38 9z')+brush('M12 17l39-5-13 15-24 5zm5 17 15-3-6 16-7 1zm18 1 16-17 2 23-22 5z')+
    line('M32 29l3-8-11 8 1-7-6 6m23 7 5-7m-7 12 9-5',1.6,paper)+dot(22,39,3))
  add('chronicle',tea,/historical fiction|历史小说|歷史小說|classics|古典|名著/,
    dot(17,17,6)+glaze('M10 46V26l8 3 3-6 12 3 3-6 15 4 2 21z')+
    brush('M6 49l6-9V27l6 2v8l10-4 1-11-5-3 10-3 4-5 5 5 11 2-7 4v17l10 6-17-1q-4-18-10 3zM33 22v5h3v-5zm7 0v5h3v-5z')+waves)
  add('reed',pine,/poem|poetry|verse|诗|詩/,
    dot(43,17,6)+brush('M13 55l7-17 3 1-7 16zm8-19 6-15 2 1-5 15zm7-17 6-13-4 14zM21 39Q34 24 52 24q-16 3-31 15M29 21l-15-6 16 4z')+
    glaze('M26 21Q14 6 9 13l16 8Q16 17 11 29q11-2 16-8M35 31q16-7 22 4l-20-4q12 4 13 16-11-6-15-16zm-2 0q-9 8-4 21l5-20z'))
  add('brush',pine,/writing|essays?|journalism|calligraph|散文|随笔|写作|书法|新聞|新闻/,
    glaze('M9 48q18-8 31-5l-7 2 16 1-7 6-28 1 16-4z')+
    brush('M21 37L47 8l5 4-27 28zm-1 1c-9 0-5 8-13 10q14 0 17-7Z')+line('M26 34l3 3m13-22 4 3',1.8,paper)+dot(49,47,4))
  add('portrait',tea,/biograph|memoir|people|传记|傳記|回忆|回憶|人物/,
    dot(42,23,11,'currentColor')+brush('M10 52q0-8 13-13l2-4-4-9q-6-11 6-13-3-9 7-4l1 4q9 1 7 9l-1 2 4 5-4 1-1 6h-7l2 4q15 3 16 10l-19-1-8 3zm14-13 5 10 4-9-4 4z')+dot(50,47,3))
  add('scroll',tea,/history|archaeolog|ancient|历史|歷史|考古|史学|史學/,
    turn(-12,glaze('M18 16h28l-3 33H14z')+brush('M11 13l37-1 4 4-3 5H13l-3-4zm3 3v3h2v-3zM9 45l37-1 4 5-4 4H11l-4-4zm4 2v4h2v-4z')+
    line('M37 25v13m-6-12-1 9m-5-9-1 12',1.8,paper)+dot(37,41,2.2)))
  add('pages',pine,/literary|literature|文学|文學|prose/,
    glaze('M11 14q17 3 21 10 7-11 22-12l-5 26-17 10q-8-7-20-8z')+
    brush('M6 21l4 1 1 19q12-1 20 6l-1-23 3-1v24q9-8 18-8l3-20 4-1-4 26q-10-2-22 8-11-8-23-6z')+
    line('M16 24l9 4m-9 3 9 3m14-6 8-6m-8 12 7-5',1.6,paper)+brush('M41 17l6-3-2 13-2-2-4 4Z',red))
  add('lantern',plum,/\bfiction\b|novels?|小说|小說/,
    line('M9 15q17 2 42-7M33 13v6m0 26v10',2)+glaze('M32 17c-26 0-24 29 0 29s27-29 0-29')+
    brush('M20 17l24-2-2 5-19 1zm3 26 18-1-1 5H25Z')+line('M29 21q-11 10 0 21m7-21q9 11 0 21',1.6,paper)+brush('M29 48h7l2 9-6-2-4 1z',red))

  add('lute',tea,/music|音乐|音樂|乐器/,
    turn(27,glaze('M28 21q4-4 8 0c-1 10 12 15 10 25s-24 15-28 0 11-14 10-25')+
    brush('M29 8l8-3-3 26h-5zm-4 36h15l-1 4H25Z')+line('M31 16l-2 28m4-28 2 28',1,paper)+line('M26 12h12m-12 4h12',2)+dot(38,38,3)))
  add('stage',plum,/drama|cinema|film|theat|performing|影视|戏剧|電影|电影|戲劇|舞蹈/,
    glaze('M13 15q18-7 38 1Q48 50 33 54 15 48 13 15')+brush('M14 15q13-6 18 12 3-16 18-12L40 29l6-1-10 11-3-9-7 9-8-11 8 1zM25 42q7 5 15-1l-7 8z')+
    line('M21 25l7 3m9 0 6-4',2,paper)+dot(32,16,3))
  add('fan',plum,/\barts?\b|painting|design|艺术|藝術|绘画|美术|美術|设计/,
    glaze('M5 27Q30-3 59 25L33 51Z')+brush('M5 27q26-31 54-2l-5 5Q33 11 10 32zM9 30l27 22-3 3zm47-3L31 55l-2-2z')+
    line('M16 20l16 29-5-34m7 32 4-32m-4 32 14-28',1.2,paper)+dot(32,47,3)+line('M33 50l6 6',2,red))
  add('gate',tea,/architect|construction|建筑|建築|园林|園林/,
    dot(46,17,6)+roof+brush('M12 45h6V32h4v13h6V33h8v12h6V31h4v14h7l3 4-48 2z')+waves)
  add('camera',indigo,/photo|摄影|攝影/,
    glaze('M10 21l43-2 1 27-45 2z')+brush('M8 21l14-1 3-6h13l4 5h13v7L8 28z')+dot(32,34,12,ink)+dot(32,34,8,paper)+dot(33,35,6,ink)+dot(30,32,2,paper)+dot(48,23,2))

  // Science and technology
  add('orbitals',lake,/physics|physical science|物理|物质科学|自然科学$/,
    [0,60,120].map(a=>turn(a,line('M10 32a22 8 0 1 0 44 0 22 8 0 1 0-44 0',2,a===0?ink:'currentColor'))).join('')+dot(32,32,4)+dot(21,13,2.7,ink))
  add('telescope',indigo,/astronom|space|cosmo|宇宙|天文|太空/,
    line('M21 53l10-22 13 21M31 35l1 15',2.6)+turn(-27,glaze('M26 17h26v16H26z')+brush('M10 22h15v8H10zm16-6h6v18h-6zm23-2h6v22h-6z'))+dot(14,16,4))
  add('flask',lake,/chemistry|chemical|化学|化學/,
    line('M24 12h17m-14 1v13L12 49q18 4 40 0L37 26V13',3)+glaze('M18 47l7-13q11 5 16 1l7 12z')+dot(31,31,2.2)+dot(38,42,2,paper)+dot(46,18,3))
  add('compass',pine,/math|algebra|calculus|geometry|statistic|数学|數學|代数|几何|统计/,
    glaze('M9 39q16 14 47-3Q32 58 9 39')+brush('M11 54l18-34h6l17 34-10-9-10-20-14 23zm17-42h8v9h-8z')+dot(32,18,6,ink)+dot(32,18,3,red)+line('M17 34h30',2))
  add('seed',moss,/biolog|botan|生命科学|生物|植物/,
    glaze('M30 41Q8 37 9 18q21 1 21 23M33 32Q31 9 53 10 48 35 33 32')+
    brush('M24 55q11-20 21-37L33 36l-1 6 15-6q-7 9-17 9l-2 10zM19 28l11 11-2 2z')+dot(18,13,3))
  add('herb',pine,/medicine|medical|pharmac|nursing|dentist|医学|醫學|药|藥|护理/,
    line('M35 33l14-18',7)+glaze('M14 32q2 17 18 17t18-17Z')+brush('M9 29l46-1-2 6-42 1zm15 17h15l5 6H19zM29 29Q13 29 12 15q14 1 17 14')+dot(31,21,3))
  add('peaks',pine,/nature|environment|ecology|outdoors|自然|环境|生态|環境|生態/,
    dot(43,16,7)+birds+hills+brush('M4 47l11-14 6 6 7-5 8 8 7-14 15 18-14-6-3 6-16-5-9 6z')+waves)
  add('world',lake,/earth|geograph|geolog|geophys|地球|地理|地质|地質/,
    dot(32,30,19,'currentColor')+turn(24,line('M32 12q-19 18 0 36 19-18 0-36M14 30h36M19 19q12 9 26 0M19 41q12-9 26 0',1.4,paper))+
    line('M51 15q15 30-17 38L18 55',2.6)+dot(22,27,4))
  add('glass',lake,/science|research|科学|科學|研究/,
    turn(-29,glaze('M25 9h13v23H25Z')+brush('M23 9h17v5H23zm2 19h13v5H25zm3 6h7v5h-7z'))+
    line('M38 15c21 2 17 35-4 35',4)+brush('M12 40h22l-2 3H12zm10 9h22l5 5H16Z')+dot(42,23,4))
  add('chip',lake,/comput|programm|software|informatic|internet|coding|artificial intelligence|计算机|電腦|电脑|編程|编程|人工智能|软件|互联网/,
    glaze('M17 15l31 1-1 32-32 1z')+[0,90,180,270].map(a=>turn(a,line('M23 11v8m9-9v9m9-8v8',2.5))).join('')+
    brush('M21 21h22v22H21zm4 4v14h14V25Z')+brush('M28 28h8v8h-8z',red))
  add('wheel',tea,/engineer|industr|technology|technical|electronics|mechanic|工程|机械|科技|技术|技術|电子|工业/,
    [0,45,90,135,180,225,270,315].map(a=>turn(a,brush('M27 10h10l-1 10h-8Z'))).join('')+dot(32,32,18,'currentColor')+dot(32,32,11,paper)+dot(32,32,8,ink)+dot(32,32,4,red))

  // Humanities and daily life
  add('balance',tea,/\blaw|legal|justice|法律|法学|司法/,
    glaze('M6 35h20q-10 17-20 0M38 35h20q-10 17-20 0')+line('M8 35l8-16 8 16m16 0 8-16 8 16',1.5)+
    brush('M10 16l44 1-1 3-18 1v25l11 4-29 1 13-5V21l-19-1z')+dot(32,15,4))
  add('coin',tea,/business|econom|finance|market|manage|accounting|经济|經濟|商业|商業|管理|金融|营销|財經/,
    dot(40,25,14,'currentColor')+dot(26,36,17,ink)+dot(26,36,14,tea)+line('M26 24a12 12 0 1 0 12 12',1,paper)+brush('M21 31h10v10H21Z',paper)+brush('M41 15l7 3-2 22-3-5-5 3z',red))
  add('yin',indigo,/philosoph|ethic|logic|哲学|哲學|伦理|逻辑/,
    dot(32,32,21,'currentColor')+brush('M32 11a21 21 0 0 1 0 42c15 0 14-21 0-21s-15-21 0-21',paper)+line('M32 11a21 21 0 1 1-18 10',2.5)+dot(32,22,4)+dot(32,42,4,paper))
  add('lotus',plum,/religio|spiritual|esoteri|buddhis|christian|islam|theolog|宗教|佛|基督|道教|灵性|神学/,
    dot(32,11,3)+glaze('M32 44Q17 32 32 16q15 16 0 28M9 21q17 2 20 23Q9 41 9 21m46 0q-17 2-20 23 20-3 20-23')+
    brush('M5 36q14 2 26 11Q15 51 5 36m54 0q-14 2-26 11 16 4 26-11')+waves)
  add('mind',indigo,/psych|cognitive|心理|认知/,
    glaze('M17 52l5-14Q4 11 33 10q16 0 15 17l6 9-6 1-2 8-10-1v9z')+
    line('M20 46l3-8Q7 11 33 10q15 1 15 16',2.8)+line('M29 35c-12-8-1-23 9-16s-1 18-7 12 2-9 3-5',2.1,paper)+dot(33,26,2.6))
  add('slips',moss,/education|study|studies|teach|pedagog|textbook|学校|学习|教育|教学|教材|考试/,
    turn(12,glaze('M13 15h38v34H13z')+line('M13 15v35m8-37v35m8-32v35m8-37v34m8-32v35m7-38v35',5)+line('M9 21h46M9 42h46',1.6,paper)+line('M38 21v25l5 9',2.6,red)))
  add('glyph',pine,/language|linguis|dictionary|grammar|语言|語言|外语|语法|词典|字典/,
    glaze('M9 11q19 6 43 0l-3 35-38 6z')+brush('M27 10q12 1 9 10l-5-1zM11 24l39-5 4 4-42 4zM20 27q13 15 35 22l-9 4Q26 43 20 27m18-2 6 2Q32 49 9 54q19-9 29-29')+dot(49,15,3))
  add('stack',lake,/reference|encyclop|nonfiction|non fiction|参考|百科|工具书|非虚构/,
    turn(-8,glaze('M13 13h39v32H13z')+brush('M49 13H14q-9 6 0 13h36v-3H16q-5-3 0-7h33zm4 15H17v3h32q4 3 0 6H15v3h38q7-6 0-12M46 42H11q-7 5 0 11h38v-3H14q-3-3 0-5h32Z')+brush('M24 34h7v15l-4-4-4 3z',red)))
  add('bridge',pine,/societ|sociolog|social|culture|anthropolog|humanit|社会|社會|文化|人类学|人文/,
    dot(41,17,7)+birds+glaze('M6 45l7-9 16-7 21 5 8 10h-9q-16-18-34 1z')+
    brush('M5 45q26-32 54-1l-9 1q-17-23-36 0z')+line('M9 32l2 6m9-13 1 6m10-9v6m10-4-1 6m12 1-3 6M7 34q22-18 48 0',1.8)+waves)
  add('flag',plum,/politic|government|international relations|政治|政府|外交/,
    glaze('M19 13q9-6 19 0t17-1l-6 21q-9 5-17 0t-15 0z')+brush('M19 9l3 1-5 39 17-2 6 6H7l7-5z')+dot(33,22,5,red))

  add('tea',tea,/housekeep|leisure|garden|decor|家居|园艺|家政/,
    line('M42 29q16-11 13 3-1 7-11 8M28 19q-6-5 1-11m7 9q-3-3 1-7',2.5)+
    glaze('M17 28q-7 7 4 19h20q11-10 1-19Z')+brush('M14 27l6 10L6 25l3-2 7 4zM18 26q12-10 25 0zM16 47h29l-4 4H20Z')+dot(31,21,3)+waves)
  add('bowl',tea,/cook|food|wine|dining|baking|cuisine|烹饪|美食|食谱|饮食/,
    line('M33 32L48 9m-8 22 15-17',2.2)+glaze('M9 31q22-7 46 0-4 17-22 18T9 31')+
    brush('M9 31q22 5 46 0Q35 42 9 31M21 47l22-1 2 5-25 1Z')+line('M22 25q-6-4-1-9m8 8q-5-5 1-12',1.6,'currentColor')+dot(29,30,4))
  add('echo',indigo,/linguist|phonetic|语音|语言学/,
    glaze('M8 18Q27 8 42 20l-2 22-17 1-11 8 3-11-6-2Z')+
    brush('M9 20q14-6 28-3l-2 5zM13 29l20-4-1 5zm3 7 12-3v5Z')+line('M43 24q7 5 0 12m5-18q15 12 0 24',2.5)+dot(41,30,3))
  add('moon',plum,/erotica|情欲|情色/,
    glaze('M47 15A22 22 0 1 0 51 46Q29 54 24 32 21 11 47 15')+brush('M15 46Q36 39 45 21q-2 11-20 24zM30 40q16-8 23 0l-13 1z')+
    dot(39,25,4)+dot(47,20,4)+dot(47,29,4)+dot(44,25,2,paper))
  add('stones',pine,/self help|relationship|lifestyle|meditation|yoga|生活方式|自助|人际/,
    dot(43,16,6)+glaze('M17 34q-1-9 15-9 18-1 14 7-3 5-17 5zM25 21q-4-12 7-12t5 13Z')+
    brush('M9 44q0-6 21-6t23 7q-12 5-44 0M21 32l19-2-6 3z')+waves)
  add('arrow',moss,/sport|hobbies|games|archery|运动|体育|游戏/,
    turn(42,glaze('M7 22Q32 4 57 22L46 19 32 17 9 24Z')+
    line('M8 23l24 22 24-22',1.5)+brush('M7 26Q26 4 57 25L38 19l-12 1ZM30 44l-1-29-5 1 7-12 8 12-6-1 1 29Z')+
    brush('M32 45l-6-6 1 12 5 5 5-6 1-11Z',red)))
  add('tools',lake,/technique|metal|craft|工艺|技艺/,
    turn(-24,glaze('M11 11h11v37l32-1v8H11Z')+line('M12 17h6m-6 6h4m-4 6h6m-6 6h4m10 14v5m7-4v4m7-5v5',1.6,paper)+
    brush('M28 10h22l5 10-12-1-1 24-5 3-1-28-9 1Z')+dot(38,15,2.5)))
  add('junk',lake,/travel|sail|boating|voyage|旅行|旅游|航海/,
    birds+dot(47,17,6)+glaze('M31 7Q27 25 10 37l21-2zm4 9q4 14 15 21l-15-2z')+
    brush('M31 8h2l1 34h-4zM7 39q24 4 49-1l-9 8-30 1z')+line('M22 25l7-1m-11 7 11-2m7 1 5 1',1.3,paper)+waves)
  add('cloud',lake,/^other|miscellaneous|其他|其它/,
    dot(42,18,8)+birds+glaze('M6 39q-2-10 12-10 9-18 22 1 18-3 17 9z')+
    brush('M10 40q-1-10 10-9 7-16 21 0 14-2 12 8-2-7-14-6-9-13-17 1-9-1-12 6zM9 43l39-2-6 3z')+waves)
  add('sands',tea,/time travel|时空旅行/,
    glaze('M17 14h30L36 32l11 18H17l12-18z')+brush('M14 10h36l-3 6H16zm1 38h35l-2 6H14zm5-5 12-8 11 9z')+
    line('M18 16q2 11 13 16L18 48m28-32q-2 10-12 16l12 16',2)+brush('M26 24h12l-6 9z',red))
  add('comet',plum,/apocalyp|末日/,
    brush('M52 7Q47 30 26 42l9-15-21 7 18-12-8-1z')+glaze('M7 55q1-23 21-23T51 8Q50 52 7 55')+dot(20,43,10)+line('M13 43q1-5 7-6',1.8,paper))
  add('rocket',indigo,/space opera|太空歌剧/,
    turn(37,glaze('M21 40q-1-22 11-34 14 15 10 34z')+brush('M23 27l-9 9v13l9-6zm18 0 9 9v13l-9-6zm-17 12h16v5H24Z')+
    dot(32,24,6,ink)+dot(32,24,3,paper)+brush('M27 45h10l-5 13z',red)))
  add('horizon',moss,/utopian|乌托邦/,
    dot(32,22,10)+birds+hills+brush('M8 49l9-15 8 7 10-5q-9 9-27 13M37 42l11-13 10 14-9-4-9 5z')+waves)

  add('crane',lake,/birds|飞鸟|鸟类/,
    dot(42,15,7)+glaze('M29 34Q17 12 4 16l9 9-5-1 6 6-2 1 18 7')+
    brush('M8 45l18-12Q36 6 56 8l-9 7 6-1-9 8 5-1-12 9-2 7 12-8 6 1 8 5-11-2q-12 9-24 8z')+dot(49,29,2.5))
  add('cat',tea,/cats|猫/,
    dot(18,17,6)+glaze('M17 13l12 8h10l10-8-2 19Q37 45 17 32Z')+
    brush('M23 36q-9 17 5 17l17-1q3-11-6-16l-7 10zM21 25l8 3q-4 6-8-3m21 0-7 3q4 6 7-3')+line('M41 50q16 1 11-9',3))
  add('paw',tea,/dogs|pets|宠物/,
    glaze('M19 39q13-22 25-1 11 18-12 11-25 8-13-10')+
    dot(14,29,5,ink)+dot(25,19,6,ink)+dot(39,18,6,ink)+dot(50,29,5,ink)+dot(33,41,4))
  add('fish',lake,/fish|marine|鱼类/,
    glaze('M7 34q17-23 39-3l11-11-2 12 3 10-12-7Q24 54 7 34')+
    brush('M21 23l11-10 8 14zM24 42l7 8 5-10zM17 26q14 6 3 16 6-9-3-16')+dot(15,32,2.5)+waves)
  add('shield',lake,/defen[sc]e|protection|防护/,
    glaze('M13 17l19-8 19 8Q50 43 32 54 14 43 13 17')+
    brush('M17 20l15-7v36q14-10 15-29l-15-7v36Q17 37 17 20')+line('M22 29l8 8 13-16',3,paper)+dot(32,15,3))
  add('bolt',indigo,/electric|电学/,
    glaze('M9 29q-4-10 8-11 8-15 23-6 17-2 15 14z')+
    brush('M34 17L15 39l16-3-5 22 23-31-15 3 7-13z')+dot(48,44,3))
  add('pulse',plum,/heart|cardio|心脏/,
    glaze('M32 50C-12 23 18 2 32 20 49 0 76 24 32 50')+
    brush('M4 34l16-2 6-16 8 22 5-14 5 7 17 2-19 2-2-4-7 17-7-23-4 10z'))
  add('grain',moss,/farm|agricult|农业/,
    line('M14 54q9-24 29-42',2)+glaze('M15 51Q14 33 6 26l3 19 8 9q11-15 29-13-12-9-31 10')+
    [0,1,2].map(i=>dot(23+i*6,27-i*6,4,tea)+dot(31+i*6,33-i*6,4,ink)).join('')+dot(46,10,3))
  add('spark',indigo,/stars|星辰/,
    glaze('M9 30q17-19 42-13L39 47 18 49z')+brush('M29 8l4 18 20 5-19 4-5 21-4-21-19-4 18-4zM46 10l2 6 7 2-7 2-2 7-2-7-6-2 6-2Z')+dot(46,44,4))
  add('flame',plum,/fire|heat|热能/,
    glaze('M16 46q-9-13 7-26v9Q37 19 30 6q26 17 16 30l7-6q2 21-16 21z')+
    brush('M19 48l11-23q-1 11 5 11l5-7q7 22-8 23z',red)+line('M12 54h42',3))
  add('lamp',tea,/inspiration|灵感/,
    dot(32,24,14,'currentColor')+brush('M16 31q14 8 32 0-1 10-14 11l1 7 11 3H18l11-4v-6q-10 0-13-11')+
    brush('M32 32Q20 28 33 9q-1 7 4 11 5 9-5 12',red)+dot(32,26,3,paper))
  add('lock',pine,/security|safety|安全/,
    line('M21 29V19a11 11 0 0 1 22 0v10',4)+glaze('M11 25l42-1-1 24-40 2z')+
    brush('M11 24l42-1v6l-42 1zm19 13h4l2 8h-8z')+dot(32,36,4))
  add('abacus',tea,/accounting|会计/,
    turn(-10,line('M9 16h46v32H9zm1 12h44',3)+[16,24,32,40,48].map((x,i)=>
      line('M'+x+' 17v30',1)+dot(x,22,3.5,tea)+dot(x,33+i%2*6,3.5,i===2?red:ink)+dot(x,43,3,tea)).join('')))
  add('bottle',lake,/wine|ceramic|陶瓷/,
    glaze('M24 11h16c-9 14 15 17 4 39H20c-10-21 12-27 4-39')+
    brush('M23 10h18l-1 4H24zm-3 37h24l-3 6H23zM19 40l8-12 6 9 7-5 6 9-15-3z')+dot(34,26,4))
  add('chess',tea,/chess|棋/,
    glaze('M13 12h39v40H13z')+[0,90].map(a=>turn(a,line('M17 16v32m10-32v32m10-32v32m10-32v32',1.5))).join('')+
    dot(27,27,7,ink)+dot(37,37,7,paper)+dot(47,17,6))
  add('ball',moss,/ball|球类/,
    dot(32,32,21,'currentColor')+brush('M32 22l11 8-4 12H25l-4-12zm-2 3V11h4v14zM11 24l13 6-1 3-13-6zm41 0-11 5 1 4 11-6zM19 49l6-10 3 1-6 11zm25 0-6-10-3 1 6 11z')+dot(32,32,5))

  add('river',lake,/river|ocean|水上/,
    dot(39,17,7)+birds+glaze('M6 43Q19 16 40 28q10 6 18 2-10 14-27 8l-6-1z')+
    brush('M5 47q30-19 48-4-14-2-19 2-11 3-29 2M12 32q8-14 18-9-13 2-18 9')+waves)
  add('carriage',tea,/automotive|transport|汽车/,
    glaze('M10 20h34v20H10z')+brush('M6 17l10-6 25 1 8 5zM7 37l51-3v4L8 42zm9-16h6v13h-6zm15 0h6v12h-6z')+
    dot(24,43,10,ink)+dot(24,43,6,paper)+dot(24,43,3))
  add('virus',moss,/diseas|virolog|病毒/,
    [0,60,120,180,240,300].map(a=>turn(a,line('M32 11v10',2.5)+dot(32,11,3,ink))).join('')+
    dot(32,32,15,'currentColor')+dot(27,26,3.5,paper)+dot(36,36,5,red))
  add('deer',tea,/mammal|鹿/,
    line('M29 29L14 17l-2-8m10 14-1-11m14 17 14-12 3-9M40 24l4-13',2.7)+
    glaze('M20 26l12 4 12-4-3 16-9 13-9-12Z')+
    brush('M24 34Q13 36 9 26l12 2zm16-1q12 3 16-8l-12 2zM26 37l4 4-4-1zm9 3 5-4-1 4z')+dot(32,49,3))
  add('dog',tea,/canine|狗/,
    glaze('M15 21q19-14 34 0v19L33 51 16 41z')+
    brush('M24 17Q3 16 11 42l7-8zm18 0q19-2 11 25l-6-9zm-16 20h12l-6 7z')+
    dot(25,30,2,ink)+dot(40,30,2,ink)+line('M23 47q9 7 19 0',3,red))
  add('cage',moss,/pet birds|鸟笼/,
    line('M13 46q-1-31 19-31t19 31M32 15q-9-8 1-9',2.5)+glaze('M15 45q0-27 17-27t17 27Z')+
    brush('M10 46h44l-4 6H14zm10-7 8-9q5-12 13-3l4 2-5 1q-2 10-20 9')+dot(37,27,2))
  add('court',tea,/ball game|球赛/,
    dot(32,32,21,'currentColor')+turn(-25,line('M11 32h42M32 11v42M20 16q15 16 0 32m24-32Q29 32 44 48',2.2,paper)))

  // Native category IDs and English headings from /categories, checked against
  // web.archive.org/web/20251207034900/https://z-library.sk/categories.
  // Display aliases belong to the artwork, never to a generated directory.
  const roots={
    1:['fan','艺术',"Arts"],2:['telescope','天文',"Astronomy"],3:['portrait','传记与自传',"Biography & Autobiography"],4:['seed','生物与自然科学',"Biology and other natural sciences"],
    5:['coin','商业与经济',"Business & Economics"],6:['flask','化学',"Chemistry"],7:['kite','儿童读物',"Children's Books"],8:['panels','漫画与图像小说',"Comics & Graphic Novels"],
    10:['chip','计算机',"Computers"],11:['lens','犯罪、惊悚与悬疑',"Crime, Thrillers & Mystery"],12:['slips','教育与教学',"Education Studies & Teaching"],13:['wheel','工程',"Engineering"],
    14:['lantern','小说',"Fiction"],17:['scroll','历史',"History"],18:['tea','家居与休闲',"Housekeeping & Leisure"],20:['balance','法学与法律',"Jurisprudence & Law"],
    21:['glyph','语言',"Languages"],22:['echo','语言学',"Linguistics"],23:['compass','数学',"Mathematics"],24:['herb','医学',"Medicine"],
    25:['peaks','自然、动物与宠物',"Nature, Animals & Pets"],26:['cloud','其他',"Others"],27:['orbitals','物理',"Physics"],28:['reed','诗歌',"Poetry"],
    29:['mind','心理学',"Psychology"],30:['stack','参考书',"Reference"],31:['lotus','宗教与灵性',"Religion & Spirituality"],32:['plum','言情小说',"Romance"],
    33:['glass','综合科学',"Science (General)"],34:['orbit','科幻',"Science Fiction"],35:['stones','自助、人际与生活',"Self-Help, Relationships & Lifestyle"],
    36:['bridge','社会、政治与哲学',"Society, Politics & Philosophy"],37:['arrow','运动、爱好与游戏',"Sports, Hobbies & Games"],38:['tools','技术',"Technique"],
    39:['junk','旅行',"Travel"],311:['bowl','烹饪、美食与酒',"Cookbooks, Food & Wine"],712:['moon','情色文学',"Erotica"],
    722:['world','地球科学',"Earth Sciences"],794:['tower','奇幻',"Fantasy"]
  }
  const detail={
    573:['yin','平行世界',"Alternate Realities"],933:['pages','选集与短篇',"Anthologies & Short Stories"],934:['comet','末日科幻',"Apocalyptic"],
    828:['chip','赛博朋克',"Cyberpunk"],825:['eclipse','反乌托邦小说',"Dystopian Fiction"],574:['tower','科幻奇幻',"Fantasy Fiction"],
    575:['orbitals','高科技与硬科幻',"High Tech & Hard Sci-Fi"],823:['sword','军事科幻',"Military Science Fiction"],577:['telescope','其他科幻',"Other Sci-Fi"],
    826:['rocket','太空歌剧',"Space Opera"],827:['arrow','太空西部',"Space Western"],829:['wheel','蒸汽朋克',"Steampunk"],
    822:['night','超自然小说',"Supernatural Fiction"],931:['sands','时间旅行',"Time Travel"],930:['gate','都市小说',"Urban Fiction"],
    824:['horizon','乌托邦小说',"Utopian Fiction"],932:['kite','青少年科幻',"Young Adult"]
  }

  const byKey=new Map(motifs.map(m=>[m.key,m]))
  function known(id,name){
    const entry=roots[id]||detail[id]
    if(!Array.isArray(entry))return
    const [,zh,en]=entry
    if(name===zh||name.toLowerCase()===en.toLowerCase())return entry
  }
  function label(id,name){return known(id,name)?.[1]}
  // Subcategory IDs, grouped by native parent. No dependence on display order.
  const subjects={
    // Arts
    1:{
      40:'gate',49:'coin',51:'shield',46:'panels',754:'crane',179:'echo',
      47:'plum',44:'stage',41:'fan',50:'scroll',53:'tower',42:'lute',
      56:'brush',48:'lantern',43:'camera',45:'stones',853:'pages',54:'slips',
      52:'tools',852:'glyph',
    },
    // Astronomy
    2:{
      855:'seed',854:'yin',856:'rocket',57:'portrait',58:'telescope',62:'orbitals',
      60:'horizon',63:'orbit',61:'scroll',64:'junk',65:'spark',66:'comet',
      67:'cloud',
    },
    // Biography & Autobiography
    3:{
      68:'fan',70:'coin',72:'slips',73:'lute',74:'brush',75:'camera',
      76:'portrait',77:'scroll',78:'moon',79:'pages',80:'herb',857:'lantern',
      81:'stack',82:'bridge',83:'flag',84:'glyph',85:'lotus',86:'glass',
      87:'shield',88:'arrow',89:'stage',90:'plum',91:'lens',92:'sword',
    },
    // Biology and other natural sciences
    4:{
      859:'bottle',
      863:'portrait',862:'chip',94:'seed',97:'orbitals',98:'compass',99:'wheel',
      109:'glass',100:'peaks',858:'crane',101:'spark',110:'scroll',741:'pulse',
      864:'fish',102:'lens',103:'flask',860:'cloud',108:'stones',865:'herb',
      104:'grain',105:'reed',106:'shield',107:'cat',
    },
    // Business & Economics
    5:{
      111:'abacus',112:'chip',121:'compass',867:'slips',819:'coin',866:'scroll',
      773:'portrait',757:'wheel',122:'grain',774:'lens',116:'junk',113:'bridge',
      123:'gate',124:'orbitals',756:'cloud',118:'tea',125:'pages',119:'brush',
      115:'tools',758:'tower',117:'balance',114:'fan',120:'bowl',820:'arrow',
    },
    // Chemistry
    6:{
      126:'lens',133:'seed',135:'flask',130:'scroll',127:'stones',131:'glass',
      128:'grain',129:'orbitals',132:'wheel',
    },
    // Children's Books
    7:{
      136:'chess',137:'cat',138:'fan',139:'wheel',140:'panels',141:'chip',
      142:'seed',143:'slips',144:'tower',145:'world',146:'reed',147:'scroll',
      148:'lantern',149:'stage',150:'pages',151:'lens',718:'cloud',868:'brush',
      152:'lotus',153:'orbit',154:'glass',155:'arrow',
    },
    // Comics & Graphic Novels
    8:{
      156:'moon',157:'panels',158:'brush',159:'kite',160:'scroll',161:'stack',
      163:'shield',164:'spark',165:'lens',762:'cloud',166:'orbit',167:'sword',
    },
    // Computers
    10:{
      168:'abacus',760:'tools',169:'mind',870:'cloud',170:'coin',171:'scroll',
      172:'fan',173:'glass',174:'chip',175:'lock',176:'wheel',869:'compass',
      177:'stack',180:'camera',181:'stage',182:'tower',183:'bolt',184:'tea',
      871:'portrait',185:'pages',187:'world',188:'slips',189:'moon',190:'lute',
      191:'panels',192:'bridge',193:'seed',194:'flag',195:'gate',775:'stones',
      196:'chess',197:'brush',198:'glyph',199:'shield',200:'night',186:'junk',
    },
    // Cookbooks, Food & Wine
    311:{
      875:'grain',874:'bowl',844:'tea',838:'plum',839:'flame',846:'slips',
      843:'fan',872:'lotus',845:'world',842:'gate',873:'moon',847:'bolt',
      848:'herb',840:'seed',841:'bottle',
    },
    // Crime, Thrillers & Mystery
    11:{
      876:'eclipse',
      201:'sword',202:'stack',204:'tea',205:'lens',206:'scroll',207:'balance',
      208:'herb',209:'shield',211:'cloud',212:'moon',213:'gate',214:'flag',
      215:'mind',216:'panels',218:'pages',219:'night',220:'chip',221:'bolt',
      818:'lock',877:'kite',
    },
    // Earth Sciences
    722:{
      288:'scroll',743:'stack',744:'flask',287:'compass',15:'world',16:'stones',
      491:'orbitals',291:'fish',290:'cloud',134:'spark',292:'tools',745:'junk',
      746:'glass',747:'pages',748:'bridge',749:'seed',750:'flame',
    },
    // Education Studies & Teaching
    12:{
      223:'gate',224:'reed',225:'echo',878:'chip',226:'slips',228:'tools',
      229:'mind',231:'pages',232:'kite',233:'tower',234:'scroll',235:'tea',
      236:'portrait',237:'world',879:'lens',239:'yin',238:'seed',240:'brush',
      241:'lotus',242:'lamp',244:'stack',243:'glyph',245:'panels',721:'wheel',
    },
    // Engineering
    13:{
      246:'rocket',880:'grain',723:'carriage',724:'seed',247:'flask',248:'bridge',
      249:'chip',250:'gate',251:'bolt',252:'flame',253:'tools',254:'compass',
      725:'peaks',255:'fish',256:'tower',257:'wheel',258:'mind',259:'portrait',
      260:'echo',
    },
    // Erotica
    712:{
      713:'camera',714:'panels',881:'moon',715:'lantern',810:'kite',524:'plum',
      716:'cloud',
    },
    // Fantasy
    794:{
      834:'night',835:'kite',830:'tower',882:'scroll',831:'lantern',832:'yin',
      576:'cloud',578:'chess',836:'shield',833:'sword',837:'gate',
    },
    // Fiction
    14:{
      811:'moon',
      261:'sword',262:'flag',263:'stack',265:'scroll',266:'spark',768:'stage',
      769:'brush',269:'tea',270:'chronicle',271:'night',272:'fan',273:'pages',
      274:'yin',275:'tower',276:'junk',883:'lantern',770:'cloud',277:'bridge',
      278:'mind',279:'lotus',281:'reed',283:'shield',284:'arrow',285:'plum',
      286:'world',812:'kite',
    },
    // History
    17:{
      299:'grain',886:'flag',294:'pages',298:'chronicle',295:'stones',300:'tower',
      301:'horizon',302:'seed',807:'gate',887:'lamp',303:'bridge',884:'brush',
      806:'lotus',809:'moon',304:'lute',808:'sword',305:'junk',297:'shield',
      885:'wheel',888:'scroll',306:'peaks',307:'world',
    },
    // Housekeeping & Leisure
    18:{
      314:'balance',
      755:'kite',310:'bottle',55:'brush',312:'fan',319:'plum',313:'chess',
      308:'seed',321:'flame',315:'glyph',316:'reed',322:'tea',318:'tower',
      761:'cloud',317:'pages',766:'stage',320:'tools',
    },
    // Jurisprudence & Law
    20:{
      889:'flag',349:'coin',350:'shield',351:'scroll',352:'gate',353:'lock',
      355:'lens',356:'night',357:'peaks',358:'tea',359:'world',360:'balance',
      776:'brush',361:'tools',890:'glass',362:'stack',363:'yin',777:'herb',
      364:'tower',365:'lotus',366:'sword',
    },
    // Languages
    21:{
      896:'world',891:'moon',367:'bottle',894:'chip',368:'glyph',369:'balance',
      370:'stack',377:'pages',382:'scroll',892:'peaks',372:'plum',373:'cloud',
      378:'gate',385:'tower',374:'brush',799:'lotus',379:'lamp',893:'stones',
      380:'lute',381:'fan',795:'tea',375:'panels',798:'junk',376:'echo',
      801:'reed',384:'horizon',386:'bridge',796:'seed',383:'lantern',800:'slips',
      895:'lens',797:'flag',
    },
    // Linguistics
    22:{
      898:'tools',389:'scroll',387:'glyph',897:'panels',900:'echo',899:'mind',
      390:'brush',388:'bridge',391:'fan',
    },
    // Mathematics
    23:{
      392:'abacus',393:'lens',394:'tools',395:'wheel',396:'stack',397:'chip',
      398:'glyph',399:'pages',400:'brush',401:'stones',402:'spark',403:'slips',
      404:'arrow',405:'yin',406:'chess',407:'compass',408:'bridge',901:'scroll',
      409:'lamp',410:'balance',730:'world',411:'flask',412:'glass',731:'reed',
      413:'grain',414:'coin',415:'echo',416:'flag',417:'peaks',732:'cloud',
      418:'kite',419:'lock',420:'fan',421:'orbitals',422:'pulse',
    },
    // Medicine
    24:{
      423:'portrait',424:'moon',425:'pulse',426:'herb',427:'glass',428:'tools',
      429:'shield',430:'grain',431:'virus',904:'bolt',433:'flask',434:'fan',
      435:'world',436:'yin',909:'lamp',910:'lens',437:'pages',438:'reed',
      911:'scroll',439:'tea',440:'lock',441:'comet',432:'bowl',442:'stack',
      443:'slips',444:'orbitals',445:'seed',906:'fish',446:'echo',742:'chip',
      447:'lantern',905:'kite',448:'stones',449:'night',729:'cloud',902:'compass',
      450:'cat',451:'bottle',452:'spark',814:'mind',907:'bridge',813:'telescope',
      908:'horizon',453:'sword',454:'plum',455:'balance',903:'junk',456:'crane',
      457:'lotus',
    },
    // Nature, Animals & Pets
    25:{
      752:'fan',
      309:'herb',458:'paw',459:'crane',460:'cat',461:'stones',462:'dog',
      463:'spark',464:'lens',465:'scroll',466:'bottle',467:'arrow',468:'kite',
      469:'deer',470:'junk',471:'comet',472:'pages',473:'peaks',474:'seed',
      475:'cage',476:'fish',477:'brush',478:'moon',479:'tea',480:'shield',
      481:'bowl',482:'reed',483:'telescope',484:'cloud',
    },
    // Others
    26:{
      912:'stage',
    },
    // Physics
    27:{
      486:'telescope',733:'orbitals',734:'yin',487:'stones',488:'bolt',489:'pulse',
      490:'slips',913:'scroll',500:'lens',492:'wheel',493:'compass',494:'arrow',
      495:'bridge',496:'tools',497:'balance',498:'junk',736:'spark',499:'glass',
      735:'cloud',501:'world',502:'flame',503:'chip',504:'grain',737:'sands',
      505:'gate',506:'fan',738:'flask',739:'pages',507:'orbit',821:'tea',
    },
    // Poetry
    28:{
      914:'grain',508:'flag',509:'scroll',510:'moon',511:'reed',512:'horizon',
      513:'seed',514:'pages',515:'lantern',516:'stack',915:'lotus',517:'lamp',
      518:'lute',916:'brush',519:'fan',520:'peaks',
    },
    // Psychology
    29:{
      919:'world',
      521:'herb',778:'mind',779:'seed',780:'pulse',526:'slips',917:'lens',
      527:'night',528:'scroll',918:'balance',781:'moon',782:'lamp',816:'bridge',
    },
    // Reference
    30:{
      530:'sands',531:'world',532:'coin',534:'stack',535:'seed',536:'gate',
      537:'cloud',538:'slips',533:'glyph',539:'brush',
    },
    // Religion & Spirituality
    31:{
      923:'orbit',815:'yin',540:'pages',541:'lotus',542:'lamp',543:'night',
      544:'tower',545:'moon',924:'seed',546:'spark',547:'scroll',549:'cloud',
      550:'bridge',551:'slips',552:'stack',920:'sword',553:'horizon',817:'reed',
      922:'brush',753:'glass',921:'plum',
    },
    // Romance
    32:{
      927:'lantern',554:'stack',555:'pages',802:'night',805:'moon',557:'tower',
      558:'gate',559:'scroll',560:'bridge',803:'kite',561:'sword',926:'seed',
      562:'plum',563:'spark',564:'lotus',565:'stage',566:'arrow',567:'orbit',
      940:'wheel',568:'sands',804:'fan',
    },
    // Science (General)
    33:{
      928:'scroll',569:'world',740:'glass',570:'orbitals',572:'brush',571:'pages',
      767:'lamp',
    },
    // Self-Help, Relationships & Lifestyle
    35:{
      582:'lock',583:'sands',584:'herb',585:'fan',587:'plum',588:'bowl',
      178:'chip',589:'balance',590:'lotus',591:'arrow',592:'tea',593:'pulse',
      595:'moon',596:'bridge',598:'shield',719:'cloud',599:'seed',600:'kite',
      601:'mind',604:'junk',606:'lantern',529:'echo',607:'gate',608:'reed',
    },
    // Society, Politics & Philosophy
    36:{
      609:'scroll',95:'portrait',610:'yin',611:'fan',936:'balance',612:'world',
      613:'pages',614:'stack',935:'compass',615:'gate',620:'bridge',616:'brush',
      617:'lamp',720:'cloud',764:'reed',937:'slips',619:'flag',621:'tower',
      622:'glass',623:'tea',624:'sword',625:'plum',
    },
    // Sports, Hobbies & Games
    37:{
      626:'kite',627:'arrow',628:'court',632:'wheel',629:'junk',630:'pulse',
      314:'chess',631:'peaks',633:'sword',634:'ball',938:'panels',635:'grain',
      636:'shield',637:'fish',638:'yin',639:'bolt',640:'flag',641:'cloud',
      642:'horizon',643:'lamp',644:'slips',645:'river',646:'stones',
    },
    // Technique
    38:{
      647:'rocket',648:'abacus',649:'echo',650:'gate',651:'stones',652:'fan',
      653:'cloud',654:'bolt',655:'lens',656:'tools',657:'tea',658:'chip',
      659:'orbit',660:'mind',661:'pulse',662:'tower',663:'camera',664:'panels',
      665:'flame',666:'seed',671:'compass',667:'bowl',668:'bottle',669:'lamp',
      670:'wheel',672:'brush',726:'river',673:'orbitals',674:'sword',675:'balance',
      676:'shield',678:'comet',677:'arrow',679:'glass',680:'flask',727:'spark',
      681:'coin',682:'pages',683:'peaks',684:'scroll',685:'lock',686:'bridge',
      687:'kite',688:'carriage',689:'slips',690:'junk',691:'fish',
    },
    // Travel
    39:{
      692:'grain',693:'tower',694:'world',695:'horizon',696:'peaks',697:'bridge',
      698:'bowl',699:'lute',700:'moon',701:'panels',702:'stack',703:'compass',
      704:'gate',705:'junk',706:'lamp',707:'cloud',708:'pages',709:'camera',
      710:'brush',711:'flag',
    },
  }
  function resolve(item){
    const {id,title,name,label}=item
    const short=title||name||label
    const preset=known(id,short)
    if(preset)return byKey.get(preset[0])
    const subject=byKey.get(subjects[item.parent]?.[id])
    if(subject)return subject
    if(id==='930'&&short==='Urban fantasy')return byKey.get('gate')
    const text=(short+' '+label).toLowerCase().replaceAll('-',' ')
    return motifs.find(m=>m.match.test(text))
  }
  // An irregular pool of pigment, with a second, drier edge and a fine wash.
  const wash=brush('M4 30Q3 11 27 6L24 8Q46 0 58 22L55 19Q66 45 45 55L49 51Q29 67 9 47L13 49Z','currentColor',.10)+
    brush('M7 31C6 8 47-6 57 28L54 22Q64 43 44 52L47 48C17 65 4 42 7 31','currentColor',.10)+
    brush('M3 26Q7 10 24 5L14 10 24 7Q7 16 3 26M58 43Q52 56 33 60l12-5-9 2Z','currentColor',.22)
  const flecks=brush('M8 24l2-6 5-3-5 8zm1 17 7 9-6-4zm38 12 8-8-3 5zM20 10l12-5-4 3zM4 34l2-3v5zm48-16 4 2 3 9z','currentColor',.32)
  const grain=brush('M7 34q27-6 47-6l-31 5zm7 8 34-8-9 4zm1-16 29-7-15 5zm5 23 35-9-12 5z',paper,.13)
  function render(item,parent){
    const n=Number(item.id)||0
    const family=parent&&resolve(parent)
    const motif=resolve(item)||family||byKey.get('cloud')
    const tint=family?.tint||motif.tint
    const mist=turn(n%8*45,wash+flecks)
    const stamp=parent?brush('M49 44l8-1v12h-9z',red)+line('M51 47h4l-1 2h-3v3h4',1.1,paper):''
    return `<svg xmlns="http://www.w3.org/2000/svg" class="i category-art" data-art="${motif.key}" viewBox="0 0 64 64" aria-hidden="true"><g color="${tint}">${mist}</g><g color="${motif.tint}" opacity=".94">${motif.art}${grain}</g>${stamp}</svg>`
  }
  return {render,label}
})()
