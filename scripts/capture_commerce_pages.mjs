/**
 * Headless browser screenshots of real admin operations and customer order tracking.
 * Auth cookies are written only to /tmp by the E2E suite; never upload them as artifacts.
 * No additional npm packages are needed (Node 22 native WebSocket).
 */
import {spawn} from 'node:child_process'
import {readFile,writeFile,mkdtemp,mkdir,rm} from 'node:fs/promises'
import {tmpdir} from 'node:os'
import {join} from 'node:path'

const delay=ms=>new Promise(resolve=>setTimeout(resolve,ms))
const config=JSON.parse(await readFile('/tmp/tapost-commerce-screenshot.json','utf8'))
const browserDir=await mkdtemp(join(tmpdir(),'tapost-browser-'))
const chrome=process.env.CHROME || 'google-chrome'
const proc=spawn(chrome,[
  '--headless=new','--no-sandbox','--disable-gpu','--hide-scrollbars',
  '--no-first-run','--no-default-browser-check',
  '--remote-debugging-address=127.0.0.1','--remote-allow-origins=*',
  '--remote-debugging-port=0','--user-data-dir='+browserDir,'about:blank'
],{stdio:'ignore'})
let ws
try{
  let port=null
  for(let n=0;n<80;n++){
    try{port=Number((await readFile(join(browserDir,'DevToolsActivePort'),'utf8')).split('\n')[0]);break}
    catch{await delay(150)}
  }
  if(!port)throw new Error('Chrome did not open a local debug port')
  const tabs=await (await fetch('http://127.0.0.1:'+port+'/json/list')).json()
  const tab=tabs.find(t=>t.type==='page')
  if(!tab)throw new Error('Chrome did not create a page')
  ws=new WebSocket(tab.webSocketDebuggerUrl)
  await new Promise((resolve,reject)=>{ws.onopen=resolve;ws.onerror=reject})
  let seq=0
  const pending=new Map()
  ws.onmessage=event=>{
    const response=JSON.parse(event.data)
    const item=pending.get(response.id)
    if(item){
      pending.delete(response.id)
      response.error?item.reject(new Error(response.error.message)):item.resolve(response.result)
    }
  }
  const send=(method,params={})=>new Promise((resolve,reject)=>{
    const id=++seq
    pending.set(id,{resolve,reject})
    ws.send(JSON.stringify({id,method,params}))
  })
  await send('Page.enable')
  await send('Network.enable')
  await send('Runtime.enable')
  for(const cookie of config.admin){
    const result=await send('Network.setCookie',{
      name:cookie.name,value:cookie.value,url:'http://127.0.0.1:5173/',
      path:'/',httpOnly:true
    })
    if(result.success===false)throw new Error('Unable to set CI-only session cookie')
  }
  await mkdir('screenshots-ci',{recursive:true})
  async function capture(route,name,width,height,expected){
    await send('Emulation.setDeviceMetricsOverride',{
      width,height,deviceScaleFactor:1,mobile:width<=390
    })
    await send('Page.navigate',{url:'http://127.0.0.1:5173'+route})
    let ready=false
    for(let i=0;i<50;i++){
      await delay(200)
      const check=await send('Runtime.evaluate',{
        expression:'document.body ? document.body.innerText : ""',
        returnByValue:true
      })
      if(String(check.result?.value??'').includes(expected)){ready=true;break}
    }
    if(!ready)throw new Error('Expected rendered UI not found in '+name)
    await delay(300)
    const screenshot=await send('Page.captureScreenshot',{
      format:'png',captureBeyondViewport:false
    })
    const bytes=Buffer.from(screenshot.data,'base64')
    if(bytes.length<1000)throw new Error('Empty browser screenshot for '+name)
    await writeFile(join('screenshots-ci',name),bytes)
    process.stdout.write('PASS screenshot '+name+' ('+width+'px)\n')
  }
  await capture('/admin','commerce-dashboard-desktop.png',1440,900,'Operations overview')
  await capture('/admin/orders','commerce-orders-tablet.png',768,1024,'Order management')
  await capture('/admin/orders/'+config.order,'commerce-order-detail-desktop.png',1440,900,'Private customer inquiry')
  await capture('/admin/inventory','commerce-inventory-tablet.png',768,1024,'Inventory')
  await send('Network.clearBrowserCookies')
  for(const cookie of config.customer){
    const result=await send('Network.setCookie',{
      name:cookie.name,value:cookie.value,url:'http://127.0.0.1:5173/',path:'/',httpOnly:true
    })
    if(result.success===false)throw new Error('Unable to set customer CI-only cookie')
  }
  await capture('/dashboard/orders','commerce-customer-mobile.png',390,844,'My orders')
  await capture('/dashboard/orders','commerce-customer-desktop.png',1280,900,'My orders')
}finally{
  ws?.close()
  proc.kill('SIGTERM')
  await delay(450)
  await rm(browserDir,{recursive:true,force:true,maxRetries:4,retryDelay:200}).catch(()=>{})
  await rm('/tmp/tapost-profile-screenshot.json',{force:true}).catch(()=>{})
}
