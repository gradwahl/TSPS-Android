import pathlib,sys,zipfile,shutil
sdk,output,web=map(pathlib.Path,sys.argv[1:]);
with zipfile.ZipFile(sdk) as z:
    matches=[n for n in z.namelist() if n.endswith('/arm64-v8a/libnode.so') or n=='arm64-v8a/libnode.so']
    if len(matches)!=1: raise RuntimeError('Expected exactly one arm64-v8a/libnode.so')
    target=output/'bin/arm64-v8a/libnode.so';target.parent.mkdir(parents=True,exist_ok=True)
    with z.open(matches[0]) as src,target.open('wb') as dst: shutil.copyfileobj(src,dst)
    with target.open('rb') as f:
        hdr=f.read(20)
    if hdr[:6]!=b'\x7fELF\x02\x01' or int.from_bytes(hdr[18:20],'little')!=183: raise RuntimeError('Expected ELF64 AArch64')
    for i,n in enumerate(z.namelist()):
        if pathlib.PurePosixPath(n).name.lower() in ('license','license.txt','notice','notice.txt','licenses.txt') and not n.endswith('/'):
            (web/f'node-sdk-notice-{i}.txt').write_bytes(z.read(n))
