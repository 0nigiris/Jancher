// node render.mjs a|b|c [t,t,t] : без списка времён пишет видео, со списком — кадры для просмотра
import {spawn} from 'node:child_process';import {writeFileSync,mkdtempSync} from 'node:fs';import {tmpdir} from 'node:os';import {dirname,join} from 'node:path';import {fileURLToPath} from 'node:url';
const [v,list,outDir='.']=process.argv.slice(2),here=dirname(fileURLToPath(import.meta.url)),FPS=30,DUR=13.6;
const bin=process.env.CHROME,ch=spawn(bin,['--remote-debugging-port=0','--no-first-run','--hide-scrollbars','--user-data-dir='+mkdtempSync(join(tmpdir(),'jv-')),'--window-size=1080,1920'],{stdio:['ignore','ignore','pipe']});
process.on('exit',()=>{try{ch.kill()}catch{}});
const base=await new Promise(r=>{let b='';ch.stderr.on('data',d=>{b+=d;const m=b.match(/ws:\/\/([^/]+)\//);if(m)r(m[1])})});
const page=await(await fetch(`http://${base}/json/new?about:blank`,{method:'PUT'})).json();
const ws=new WebSocket(page.webSocketDebuggerUrl);await new Promise(r=>ws.onopen=r);let id=0;const wait=new Map();
ws.onmessage=e=>{const m=JSON.parse(e.data);if(m.id){wait.get(m.id)(m);wait.delete(m.id)}};
const send=(method,params={})=>new Promise((r,j)=>{const n=++id;wait.set(n,m=>m.error?j(new Error(m.error.message)):r(m.result));ws.send(JSON.stringify({id:n,method,params}))});
const js=async e=>{const r=await send('Runtime.evaluate',{expression:e,awaitPromise:true});if(r.exceptionDetails)throw new Error(r.exceptionDetails.exception?.description);return r.result.value};
await send('Emulation.setDeviceMetricsOverride',{width:1080,height:1920,deviceScaleFactor:1,mobile:false});
await send('Page.navigate',{url:'file://'+join(here,'promo.html')+'?v='+v});
for(let i=0;i<100&&!(await js('window.ok===1'));i++)await new Promise(r=>setTimeout(r,50));
const shot=async t=>{await js(`frame(${t})`);return Buffer.from((await send('Page.captureScreenshot',{format:'jpeg',quality:95})).data,'base64')};
if(list){for(const t of list.split(','))writeFileSync(join(outDir,`${v}-${t}.jpg`),await shot(+t))}
else{const names={a:'variant-a-text',b:'variant-b-glass',c:'variant-c-instrument'};
 const ff=spawn('ffmpeg',['-v','error','-y','-f','image2pipe','-framerate',FPS,'-c:v','mjpeg','-i','-','-c:v','libx264','-crf','17','-preset','fast','-pix_fmt','yuv420p','-movflags','+faststart',join(here,names[v]+'.mp4')],{stdio:['pipe','inherit','inherit']});
 for(let i=0;i<FPS*DUR;i++)if(!ff.stdin.write(await shot(i/FPS)))await new Promise(r=>ff.stdin.once('drain',r));
 ff.stdin.end();await new Promise(r=>ff.on('close',r))}
ws.close();ch.kill();process.exit(0)
