import fs from 'node:fs';
import path from 'node:path';
const base=path.resolve(process.argv[2]);const root=path.join(base,'web');const index={};
function walk(dir,baseDir=root,prefix=""){for(const e of fs.readdirSync(dir,{withFileTypes:true})){const p=path.join(dir,e.name);if(e.isSymbolicLink())throw Error(`Unexpected symlink: ${p}`);if(e.isDirectory())walk(p,baseDir,prefix);else if(e.isFile())index[prefix+path.relative(baseDir,p).split(path.sep).join('/')]=fs.statSync(p).size;}}
walk(root);
const cacheRoot=process.argv[3]?path.resolve(process.argv[3]):path.join(root,"caches");
if(process.argv[3])walk(cacheRoot,cacheRoot,"caches/");
const cacheList=JSON.parse(fs.readFileSync(path.join(cacheRoot,'caches.json'),'utf8'));
if(!Array.isArray(cacheList)||cacheList.length!==1)throw Error('Expected a single cache target');
const target=cacheList[0].name;if(!/^osrs-\d+_\d{4}-\d{2}-\d{2}$/.test(target))throw Error('Invalid cache name');
for(const f of ['index.html',...['main_file_cache.dat2','main_file_cache.idx255','keys.json','info.json'].map(x=>`caches/${target}/${x}`)])if(!(index[f]>0))throw Error(`Missing or empty ${f}`);
fs.writeFileSync(path.join(base,'asset-index.json'),JSON.stringify(index));
console.log(`${Object.keys(index).length} assets; ${Object.values(index).reduce((a,b)=>a+b,0)} bytes`);
