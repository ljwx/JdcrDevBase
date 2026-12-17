import fs from 'node:fs'
import path from 'node:path'
import os from 'node:os'
import {fileURLToPath} from 'node:url'
import {execFileSync} from 'node:child_process'
import {parse} from 'acorn'

const read = file=>fs.readFileSync(file,'utf8').replaceAll('\r\n','\n')
const decode = s=>Buffer.from(s,'base64').toString('utf8')
const run=(cmd,args)=>execFileSync(cmd,args,{encoding:'utf8',maxBuffer:64*1024*1024})
function compilerPath(){
  if(process.env.KOTLIN_PSI_CP) return process.env.KOTLIN_PSI_CP
  const cache=path.join(process.env.GRADLE_USER_HOME||path.join(os.homedir(),'.gradle'),'caches/modules-2/files-2.1')
  return ['compiler-embeddable','build-tools-api','stdlib','script-runtime','daemon-embeddable','reflect','coroutines-core-jvm'].map(name=>{
    const coroutine=name==='coroutines-core-jvm'
    const version=coroutine?'1.8.0':name==='reflect'?'1.6.10':'2.4.21'
    const artifact=(coroutine?'kotlinx-':'kotlin-')+name
    const dir=path.join(cache,coroutine?'org.jetbrains.kotlinx':'org.jetbrains.kotlin',artifact,version)
    const jar=fs.readdirSync(dir).map(hash=>path.join(dir,hash,artifact+'-'+version+'.jar')).find(f=>fs.existsSync(f))
    if(!jar)throw Error('缺少编译器依赖 '+artifact)
    return jar
  }).join(path.delimiter)
}

export function collect(repos){
  const libraries=new Map(), paths=new Map()
  for(const repo of repos){
    const root=path.resolve(repo), lib={files:[],entries:[]}
    libraries.set(root,lib)
    const files=run('git',['-C',root,'ls-files','-co','--exclude-standard','-z']).split('\0').filter(Boolean).sort()
    for(const file of files){
      const test=file.match(/^([^/]+)\/src\/(test|\w*Test)\/.*\.(kt|java|cjs|js)$/)
      if(test && test[1]!=='app' && fs.existsSync(path.join(root,file))){
        lib.files.push({path:file,module:test[1],platform:test[2],text:read(path.join(root,file)),test:true})
        continue
      }
      const match=file.match(/^([^/]+)\/src\/(main|\w+Main)\/.*\.(kt|java|js|swift|sq|sqm|xml)$/)
      if(!match||match[1]==='app')continue
      const abs=path.join(root,file)
      if(!fs.existsSync(abs))continue
      const info={path:file,module:match[1],platform:match[2],text:read(abs),pkg:''}
      const f=lib.files.push(info)-1
      if(match[3]==='kt') paths.set(abs,{lib,info,f})
      else if(['sq','sqm','xml'].includes(match[3]))continue
      else if(file.endsWith('/jdcr-hybrid.js')) indexBridge(lib,info,f)
      else throw Error('需要为新语言提供索引规则 '+file)
    }
    if(!lib.files.length) throw Error('找不到生产源码 '+repo)
  }
  const java=fileURLToPath(new URL('./接口提取.java',import.meta.url))
  const data=run('java',['-Dfile.encoding=UTF-8','-cp',compilerPath(),java,...paths.keys()])
  let current
  for(const line of data.split('\n')){
    if(!line)continue
    const [access,kind,name,start,end,sig,doc]=line.split('\t')
    if(access==='file'){
      current=paths.get(kind)
      current.info.pkg=name
      paths.delete(kind)
      continue
    }
    const {lib,info,f}=current
    const pos=info.text.slice(0,Number(start)).split('\n').length
    if(!end || Number(end)>info.text.length)throw Error('源码范围错误 '+line)
    lib.entries.push({f,name,kind,access,start:+start,end:+end,pos,sig:decode(sig),doc:decode(doc)})
  }
  if(paths.size)throw Error('源码解析不完整')
  return libraries
}

// 网页端的公开对象和 Kotlin 使用不同语法。以实际导出的属性为准，解析简写成员的实现。
function indexBridge(lib,info,f){
  const tree=parse(info.text,{ecmaVersion:'latest',locations:true})
  const body=tree.body.at(-1).expression.callee.body.body
  const expr=body.find(s=>s.expression?.left?.property?.name==='JdcrHybrid').expression
  const api=expr.right.arguments[0]
  info.pkg='window'
  const add=(name,node,kind,access='公开')=>{
    const {start,end,loc}=node
    const sig=info.text.slice(start,node.body?.start??end).trim()
    lib.entries.push({f,name,kind,access,start,end,pos:loc.start.line,sig,doc:''})
  }
  add('JdcrHybrid',expr,'对象')
  lib.entries.at(-1).sig='window.JdcrHybrid'
  const functions=new Map(body.filter(n=>n.type==='FunctionDeclaration').map(n=>[n.id.name,n]))
  for(const p of api.properties){
    const name=p.key.name
    const node=p.shorthand?functions.get(name):p
    add('JdcrHybrid.'+name,node,p.method||p.shorthand?'函数':'属性')
    if(p.method)lib.entries.at(-1).sig=info.text.slice(p.start,p.value.body.start).trim()
    functions.delete(name)
  }
  for(const [name,node] of functions)add(name,node,'函数','内部')
}
