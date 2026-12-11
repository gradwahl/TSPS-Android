import pathlib,sys,zipfile
root=pathlib.Path(sys.argv[1]); dest=pathlib.Path(sys.argv[2]);
with zipfile.ZipFile(dest,'w',allowZip64=True) as z:
    for p in sorted(root.rglob('*')):
        if p.is_symlink(): raise RuntimeError(f'Unexpected symlink {p}')
        if p.is_file():
            rel=p.relative_to(root).as_posix()
            z.write(p,rel,compress_type=zipfile.ZIP_STORED if rel.startswith('caches/') else zipfile.ZIP_DEFLATED,compresslevel=1)
print(f'Packed {dest.stat().st_size:,} bytes')
