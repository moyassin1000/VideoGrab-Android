import sys, pathlib, hashlib, gzip, struct, zipfile, subprocess, json, tempfile, os
D=pathlib.Path("dist"); version=sys.argv[1]; code=int(sys.argv[2]); tag=sys.argv[3]; signer=sys.argv[4]
ROOT="https://github.com/moyassin1000/VideoGrab-Android/releases/download/"
def sha(p):
    with open(p,"rb") as f: return hashlib.file_digest(f,"sha256").hexdigest()
def cert(p):
    s=subprocess.check_output([signer,"verify","--print-certs",str(p)],text=True)
    return next(x.split(": ",1)[1].strip().lower() for x in s.splitlines() if "Signer #1 certificate SHA-256 digest:" in x)
def ranges(p):
    size=p.stat().st_size
    with zipfile.ZipFile(p) as z:
        cuts=sorted(set([0,size,z.start_dir]+[x.header_offset for x in z.infolist()]))
        for a,b in zip(cuts,cuts[1:]):
            for start in range(a,b,65536): yield start,min(65536,b-start)
def make_patch(base,target,out):
    index={}
    with open(base,"rb") as f:
        for start,n in ranges(base):
            f.seek(start); index[hashlib.sha256(f.read(n)).digest()]=(start,n)
    with open(target,"rb") as f, gzip.open(out,"wb",compresslevel=6) as w:
        w.write(b"VGD1"+struct.pack(">Q",target.stat().st_size))
        for start,n in ranges(target):
            f.seek(start); data=f.read(n); found=index.get(hashlib.sha256(data).digest())
            if found and found[1]==n: w.write(struct.pack(">BQI",1,found[0],n))
            else: w.write(struct.pack(">BI",2,n)+data)
        w.write(b"\0")
    # Verify byte-for-byte reconstruction independently before publishing.
    h=hashlib.sha256()
    with open(base,"rb") as b,gzip.open(out,"rb") as r:
        assert r.read(4)==b"VGD1" and struct.unpack(">Q",r.read(8))[0]==target.stat().st_size
        while True:
            op=r.read(1)
            if op==b"\0": break
            if op==b"\1":
                off,n=struct.unpack(">QI",r.read(12));b.seek(off);data=b.read(n)
            elif op==b"\2":
                n=struct.unpack(">I",r.read(4))[0];data=r.read(n)
            else: raise ValueError("bad patch")
            assert len(data)==n;h.update(data)
        assert not r.read()
    assert h.hexdigest()==sha(target)
def describe(p):return {"name":p.name,"url":ROOT+tag+"/"+p.name,"size":p.stat().st_size,"sha256":sha(p)}
assets=[]
for abi in ["universal","arm64-v8a","armeabi-v7a","x86_64"]:
    p=D/("VideoGrab-"+version+("" if abi=="universal" else "-"+abi)+".apk")
    if p.exists():assets.append(dict(describe(p),abi=abi,cert=cert(p),patches=[]))
if not assets:raise SystemExit("No APK")
pinned=os.environ.get("VG_EXPECTED_CERT","").lower()
if not pinned or any(a["cert"]!=pinned for a in assets):raise SystemExit("Permanent signer mismatch; refusing release")
# Previous manifest-bearing release only; older universal and different signers are never assumed compatible.
try:
    releases=json.loads(subprocess.check_output(["gh","release","list","--limit","20","--json","tagName,isDraft"],text=True))
    for rel in releases:
        oldtag=rel["tagName"]
        if rel["isDraft"] or oldtag==tag:continue
        with tempfile.TemporaryDirectory() as tmp:
            td=pathlib.Path(tmp)
            r=subprocess.run(["gh","release","download",oldtag,"--pattern","update.json","--dir",tmp],capture_output=True)
            if r.returncode:continue
            old=json.loads((td/"update.json").read_text())
            if old["versionCode"]>=code:continue
            if old.get("permanentCert") and old["permanentCert"]!=pinned:raise SystemExit("Previous permanent signer changed; refusing release")
            for asset in assets:
                candidates=[x for x in old["assets"] if x["abi"]==asset["abi"] and x["cert"]==asset["cert"]]
                if not candidates:continue
                x=candidates[0]
                subprocess.run(["gh","release","download",oldtag,"--pattern",x["name"],"--dir",tmp],check=True)
                base=td/x["name"]
                if sha(base)!=x["sha256"] or cert(base)!=asset["cert"]:raise ValueError("Previous APK mismatch")
                patch=D/("delta-"+str(old["versionCode"])+"-"+str(code)+"-"+asset["abi"]+".gz")
                make_patch(base,D/asset["name"],patch)
                if patch.stat().st_size<asset["size"]*0.8:asset["patches"].append(dict(describe(patch),baseSha256=x["sha256"]))
                else:patch.unlink()
            break
except Exception as e:
    print("Delta generation failed; publishing verified full APKs only:",e)
    for a in assets:a["patches"]=[]
    for p in D.glob("delta-*.gz"):p.unlink()
(D/"update.json").write_text(json.dumps({"version":version,"versionCode":code,"permanentCert":pinned,"assets":assets},indent=2))
print(json.dumps(assets,indent=2))
