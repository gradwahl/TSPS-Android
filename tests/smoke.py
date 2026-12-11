"""Host-only packaging and bootstrap smoke. Does not emulate Android or TSPS gameplay."""
import hashlib,json,os,pathlib,socket,subprocess,tempfile,time,uuid,urllib.request,zipfile
KIT=pathlib.Path(__file__).resolve().parents[1]
def run(*args):subprocess.run(args,check=True)
with tempfile.TemporaryDirectory() as tmp:
    t=pathlib.Path(tmp); world=t/'world'; cache=world/'caches'; target='osrs-242_2026-11-03'; d=cache/target; d.mkdir(parents=True)
    (world/'target.txt').write_text(target); (cache/'caches.json').write_text(json.dumps([{'name':target}]))
    for f in ('main_file_cache.dat2','main_file_cache.idx255','info.json','keys.json'):(d/f).write_text('fixture')
    assets=t/'assets'; (assets/'web').mkdir(parents=True); (assets/'web/index.html').write_text('<html>fixture</html>')
    run('node',str(KIT/'index-assets.mjs'),str(assets),str(cache))
    index=json.loads((assets/'asset-index.json').read_text()); assert index[f'caches/{target}/main_file_cache.dat2']==7
    assert not (assets/'web/caches').exists()
    (world/'dist').mkdir(); (world/'dist/Server.js').write_text('''const fs=require('node:fs');const http=require('node:http');const net=require('node:net');exports.Server={main(){let blocked=false;try{new net.Socket().connect(443,'example.org')}catch{blocked=true}if(!blocked)throw Error('external TCP permitted');const srv=http.createServer((q,r)=>r.end(process.env.TSPS_OFFLINE_SESSION));srv.listen(43594);globalThis.fetch('https://example.org').then(()=>{throw Error('external fetch allowed')},()=>fs.writeFileSync('fetch-blocked','yes'));},shutdown(reason,options){fs.writeFileSync('saved-character.json','{}');options.afterPersist();process.exit(0)}};''')
    entry=world/'offline-entry.cjs';entry.write_bytes((KIT/'runtime/offline-entry.cjs').read_bytes()); session=str(uuid.uuid4())
    # Avoid collisions with another running server.
    with socket.socket() as s:s.bind(('127.0.0.1',43594))
    p=subprocess.Popen(['node',str(entry),str(world),session],stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True)
    try:
        deadline=time.monotonic()+10
        while time.monotonic()<deadline:
            if p.poll() is not None:raise AssertionError(p.communicate())
            try:
                with urllib.request.urlopen('http://127.0.0.1:43594/',timeout=.2) as r:
                    if r.read().decode()==session and (world/'fetch-blocked').exists():break
            except OSError:pass
            time.sleep(.1)
        else:raise AssertionError('local server did not start')
        (world/'offline-stop').write_text(session)
        p.wait(timeout=10);assert p.returncode==0,p.communicate()
        assert json.loads((world/'offline-status.json').read_text())['state']=='saved'
        assert (world/'saved-character.json').is_file()
    finally:
        if p.poll() is None:p.kill();p.wait()
    archive=t/'world.zip';run('python3',str(KIT/'runtime/pack-world.py'),str(world),str(archive))
    with zipfile.ZipFile(archive) as z:
        assert z.testzip() is None and z.getinfo(f'caches/{target}/main_file_cache.dat2').compress_type==zipfile.ZIP_STORED
    # Missing cache must report an error and not download.
    (d/'keys.json').unlink();p=subprocess.run(['node',str(entry),str(world),session],capture_output=True,timeout=10)
    assert p.returncode!=0 and json.loads((world/'offline-status.json').read_text())['state']=='error'
print('PASS: single-cache index, archive, bootstrap loopback, external TCP/fetch rejection, save-exit and missing-cache failure (mock server)')
