import fs from 'node:fs';
import path from 'node:path';
const root=path.resolve(process.argv[2]||'.');
function edit(file, replacements){const f=path.join(root,file);let src=fs.readFileSync(f,'utf8');for(const [old,newValue] of replacements){if(src.split(old).length!==2)throw Error(`Unexpected upstream source: ${file}: ${old}`);src=src.replace(old,newValue);}fs.writeFileSync(f,src);}
edit('server/src/main/typescript/elvarg/net/NetworkBuilder.ts',[
 ['const browserHost = process.env.BROWSER_HOST === "1";', 'const offline = process.env.TSPS_OFFLINE === "1";\n    const browserHost = process.env.BROWSER_HOST === "1";'],
 ['const http = createServer((request, response) => {','const http = createServer((request, response) => {\n      if (offline && request.url === "/__offline_ready") {\n        response.setHeader("Content-Type", "text/plain");\n        response.end(process.env.TSPS_OFFLINE_SESSION ?? "");\n        return;\n      }'],
 ['http.listen(port);','if (offline) http.listen(port, "127.0.0.1");\n    else http.listen(port);'],
 ['if (!browserHost) {\n      // node-datachannel','if (!browserHost && !offline) {\n      // node-datachannel']
]);
edit('server/src/main/typescript/elvarg/game/cache/CachePipeline.ts',[
 ['if (process.env.BROWSER_HOST === "1") {','if (process.env.TSPS_OFFLINE === "1") throw new Error("Bundled cache missing or invalid; reinstall a complete build");\n      if (process.env.BROWSER_HOST === "1") {']
]);
edit('client/config/clientEnv.ts',[
 ['useServiceWorker: !profile,','useServiceWorker: false,'],
 ['restoreLastServer: !profile,','restoreLastServer: false,'],
 ['export function getWebRtcRelayConfig(): WebRtcRelayConfig | undefined {','export function getWebRtcRelayConfig(): WebRtcRelayConfig | undefined {\n    if (process.env.REACT_APP_TSPS_OFFLINE === "1") return undefined;']
]);
console.log('Applied offline transport, cache and client patches');
