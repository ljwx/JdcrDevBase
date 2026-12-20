// 对受信任的本地仓库生成静态阅读页，运行方式见《百科生成说明》。
import {collect} from './源码索引.mjs'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { marked } from 'marked'
import hljs from 'highlight.js'
import { JSDOM } from 'jsdom'
import { chromium } from 'playwright-core'

const read = file => fs.readFileSync(file, 'utf8')
const escape = text => text.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')
const slug = text => text.trim().toLowerCase().replace(/[^\p{L}\p{N}\p{M}_ -]/gu, '').replaceAll(' ', '-')
const template = read(new URL('./阅读页模板.htm', import.meta.url))
const repos = process.argv.slice(2)
if (!repos.length) throw Error('请指定仓库根目录')
const libraries=collect(repos)
const browser = await chromium.launch(process.env.CHROME_PATH ? {executablePath:process.env.CHROME_PATH} : {channel:'chrome'})
try {
  const page = await browser.newPage()
  await page.addScriptTag({path:fileURLToPath(import.meta.resolve('mermaid/dist/mermaid.min.js'))})
  await page.evaluate(() => mermaid.initialize({
    startOnLoad:false, htmlLabels:false, flowchart:{htmlLabels:false}, securityLevel:'strict', deterministicIds:true, deterministicIDSeed:'docs',
    theme:'base', themeVariables:{primaryColor:'#e8f5f0',primaryTextColor:'#1d3d37',primaryBorderColor:'#699e93',
      secondaryColor:'#eef4fa',tertiaryColor:'#f6f7f9',lineColor:'#5b7973',fontFamily:'sans-serif',fontSize:'15px'}
  }))
  for (const root of repos) await compile(path.resolve(root,'docs'), page)
} finally {
  await browser.close()
}

async function compile(dir, page) {
  const lib=libraries.get(path.dirname(dir))
  const readDoc = file => read(path.join(dir,file))
  const home = readDoc('文档导航.md')
  const title = home.split('\n')[0].slice(2).replace(/文档导航$/, '')
  const lead = home.split('\n')[2]
  // 只合订本库正文，规范、笔记和历史记录保留在导航里。
  const folders = ['']
  if (fs.existsSync(path.join(dir,'本库文档'))) folders.push('本库文档')
  const chapters = folders.flatMap(folder => fs.readdirSync(path.join(dir,folder))
    .filter(name => name.endsWith('.md') && name!=='文档导航.md')
    .map(name => path.posix.join(folder,name)))
  const files = [...new Set([...home.matchAll(/\]\(([^#)]+\.md)\)/g)].map(m=>m[1]).filter(file=>chapters.includes(file)))]
  for (const file of chapters) {
    if (!files.includes(file)) throw Error('导航漏收 '+file)
  }
  files.push('文档导航.md')
  const sections = new Map()
  const links = []
  let diagrams = 0
  let nav = ''
  let walk = ''
  for (const [i,file] of files.entries()) {
    const id = 'd'+i
    const text = readDoc(file)
    const {document} = new JSDOM('<article>'+marked.parse(text)+'</article>').window
    const article = document.querySelector('article')
    if (article.querySelector('script,iframe,object,embed')) throw Error('文档含可执行标签 '+file)
    const anchors = new Map([['',id]])
    sections.set(file,{article,anchors})
    for (const a of article.querySelectorAll('a[id]')) {
      const old = a.id
      a.id = id+'-'+old
      anchors.set(old,a.id)
    }
    for (const [n,h] of article.querySelectorAll('h1,h2,h3,h4,h5,h6').entries()) {
      h.id = n ? id+'h'+n : id
      const key = slug(h.textContent)
      if (!anchors.has(key)) anchors.set(key,h.id)
      if (i===0 && !walk && /^代码走读|^7\.1|从一条 GET/.test(h.textContent)) walk=h.id
      if (h.tagName==='H1'||(i===0 && h.tagName==='H2')) {
        const name=h.tagName==='H1'?path.posix.basename(file,'.md'):h.textContent
        nav+=`<a href="#${h.id}" class="${h.tagName}">${escape(name)}</a>\n`
      }
    }
    if (!article.querySelector('h1')) throw Error('缺少标题 '+file)
    for (const a of article.querySelectorAll('a[href]')) links.push([file,a])
    for (const t of article.querySelectorAll('table')) {
      const wrap = document.createElement('div')
      wrap.className='table'
      t.replaceWith(wrap)
      wrap.append(t)
    }
    for (const code of article.querySelectorAll('pre > code')) {
      const lang = code.className.replace('language-','')
      const source = code.textContent.trimEnd()
      const pre = code.parentElement
      if (lang==='mermaid') {
        const svg=await page.evaluate(async ([id,src])=>(await mermaid.render(id,src)).svg,['chart'+(++diagrams),source])
        pre.outerHTML=`<figure><button class="zoom" aria-label="放大图表 ${diagrams}">${svg}<span>放大图表 ↗</span></button></figure>`
      } else {
        if (hljs.getLanguage(lang)) code.innerHTML=hljs.highlight(source,{language:lang}).value
        pre.outerHTML=`<div class="sample"><div class="toolbar">${escape(lang||'示例')}<button class="copy">复制</button></div>${pre.outerHTML}</div>`
      }
    }
  }
  for (const [file,a] of links) {
    const [target,hash=''] = decodeURIComponent(a.getAttribute('href')).split('#')
    // 链接以原稿为基准，合订后统一相对 docs 根目录。
    const local = target && !/^https?:/.test(target)
    const dest = local ? path.posix.join(path.posix.dirname(file),target) : target||file
    if (sections.has(dest)) {
      const anchor=sections.get(dest).anchors.get(hash)
      if (!anchor) throw Error(file+' 无效章节 '+a.getAttribute('href'))
      a.href='#'+anchor
    } else if (lib.files.some(f=>'../'+f.path===dest)){
      a.href='#file-'+lib.files.findIndex(f=>'../'+f.path===dest)
    } else if(dest==='开发百科.html') a.href='#top'
    else {
      if (local) {
        if (!fs.existsSync(path.resolve(dir,dest))) throw Error(file+' 无效链接 '+dest)
        a.setAttribute('href',dest+(hash?'#'+hash:''))
      }
      a.target='_blank'
      a.rel='noopener'
    }
  }
  function section(name){
    for(const {article} of sections.values()){
      const h=[...article.querySelectorAll('h2,h3')].find(h=>h.textContent===name)
      if(h)return h.id
    }
    throw Error(title+' 缺少 '+name)
  }
  const vars={library:JSON.stringify(lib).replaceAll('<','\\u003c'),care:section('核心实现与注意事项'),
    risk:section('崩溃风险与排查'),why:section('读代码时容易误解的分支'),design:section('03 架构演进'),
    title:escape(title),lead:escape(lead),nav,walk:walk||'d0',map:section('05 整体架构图'),
    body:[...sections.values()].map(s=>s.article.outerHTML).join('\n')}
  const html=template.replace(/\{\{(\w+)\}\}/g,(_,name)=>vars[name]).replace(/[ \t]+\n/g,'\n')
  fs.writeFileSync(path.join(dir,'开发百科.html'),html)
  console.log(title,lib.entries.length,'项声明',files.length,'篇',diagrams,'张图',links.length,'个链接')
}
