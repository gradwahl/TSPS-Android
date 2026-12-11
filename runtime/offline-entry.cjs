'use strict';
const fs=require('node:fs');
const path=require('node:path');
const net=require('node:net');
const root=path.resolve(process.argv[2]);
const session=process.argv[3];
if(!/^[a-f0-9-]{36}$/.test(session))throw Error('Missing startup session');
process.chdir(root);
const status=path.join(root,'offline-status.json');
let lastState;
function report(state,message=''){lastState=state;const tmp=status+'.tmp';fs.writeFileSync(tmp,JSON.stringify({session,state,message}));fs.renameSync(tmp,status);}
try {
  report('starting');
  process.on('exit',code=>{if(lastState!=='saved'&&lastState!=='error')try{report('error','Game server exited ('+code+'); inspect logs/server.log');}catch{}});
  const [major,minor]=process.versions.node.split('.').map(Number);
  if(major<22||(major===22&&minor<16))throw Error('Node 22.16+ required, got '+process.versions.node);
  require('node:sqlite'); // Full Node runtime required by upstream persistence plugin.
  const target=fs.readFileSync('target.txt','utf8').trim();
  if(!/^osrs-\d+_\d{4}-\d{2}-\d{2}$/.test(target))throw Error('Invalid cache target');
  for(const f of ['main_file_cache.dat2','main_file_cache.idx255','info.json','keys.json'])if(!fs.statSync(path.join('caches',target,f)).size)throw Error('Missing cache file: '+f);
  Object.assign(process.env,{TSPS_OFFLINE:'1',TSPS_OFFLINE_SESSION:session,BROWSER_HOST:'0',WEBSOCKET_PORT:'43594',TCP_PORT:'43594',QUEST_HELPER_AUTOSTART:'0',GATEWAY_LOGIN_HTTP_PORT:'0',DISABLE_PLAYER_BOTS:'1',WEBRTC_WORLD_ID:'',WEBRTC_WORLD_TOKEN:'',WEBRTC_SIGNAL_URL:'',WORLD_WEBSOCKET_URL:'',ANTHROPIC_API_KEY:'',OLLAMA_URL:'',BOT_RUNTIME_EVENT_LOGGING:'0',BOT_RUNTIME_TELEMETRY_ENABLED:'0',BOT_TASK_PROFILER_ENABLED:'0',TASK_SLOW_WARN_ENABLED:'0'});
  // Core gameplay only needs loopback. Refuse external HTTP and outbound TCP/DNS requests.
  const localHost=h=>['127.0.0.1','localhost','::1','[::1]'].includes(String(h||'localhost').toLowerCase());
  const originalFetch=globalThis.fetch;
  globalThis.fetch=function(input,opts){const u=new URL(typeof input==='string'||input instanceof URL?input:input.url);if(!localHost(u.hostname))return Promise.reject(Error('Offline mode: external fetch disabled'));return originalFetch(input,opts);};
  const connect=net.Socket.prototype.connect;
  net.Socket.prototype.connect=function(...args){const first=Array.isArray(args[0])?args[0]:args;const a=first[0];const host=typeof a==='object'&&a!==null?a.host:typeof a==='number'&&typeof first[1]==='string'?first[1]:undefined;if(!localHost(host))throw Error('Offline mode: external socket disabled');return connect.apply(this,args);};
  const listen=net.Server.prototype.listen;
  net.Server.prototype.listen=function(...args){const a=args[0];if(typeof a==='number'){if(typeof args[1]==='string'){if(!localHost(args[1]))throw Error('Offline mode: nonlocal bind denied');}else args.splice(1,0,'127.0.0.1');}else if(a&&typeof a==='object'&&'port' in a){if(a.host&&!localHost(a.host))throw Error('Offline mode: nonlocal bind denied');args[0]={...a,host:a.host||'127.0.0.1'};}return listen.apply(this,args);};
  const {Server}=require('./dist/Server.js');
  const stop=path.join(root,'offline-stop');
  let stopping=false;
  const timer=setInterval(()=>{if(stopping)return;try{if(fs.readFileSync(stop,'utf8').trim()!==session)return;}catch{return;}stopping=true;fs.rmSync(stop,{force:true});report('saving');Server.shutdown('Android exit',{afterPersist:()=>report('saved'),onCancelled:why=>{stopping=false;report('save-error',String(why));}});},500);
  timer.unref();
  void Server.main(['1','--disablePlayerBots']);
} catch(e){report('error',String(e.stack||e));process.exitCode=1;}
