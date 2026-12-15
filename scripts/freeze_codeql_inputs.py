import base64, hashlib, json, sys, zipfile
from pathlib import Path
from prepare_codeql_candidate import inventory, META, NS, require
import xml.etree.ElementTree as ET

SCOPES = {"composeMappingProducerClasspath", "kotlinAbiValidationCompatClasspath", "kotlin-extension"}
ZIP_SHA = "c94873f9f10f777631b8397917558d991c160c2902cd9881881f4bc33d3debc3"
MEMBERS = {
    "added-artifacts.json": "3ee2a5e759c998e84db057662ba0b8a130e7913396f429376880444050d15601",
    "advisories.json": "a304077fd0b2d54b5439c7d9b60ecc52488af14cb2c8976a6ddd5d46f98dae67",
    "app.gradle.lockfile": "780d07107608785e082e86e43898f8922b073c9bc6e102564c2a6af69a0f0bfa",
    "core.gradle.lockfile": "c18ccc43c4c24c25838d187b939c8e97cc4b2d456d556d48d15daa49cf4da2f9",
    "first-provenance.jsonl": "15ee3bd6b6dbfaf37ff490bc08ba3f9357fe0bd8aef688c012824fa4c8c8f922",
    "second-provenance.jsonl": "f5a8a29d875865fb31ba03eda5ccc08a33a34879c54c4be56f1435e3b339a44d",
    "verification-metadata.xml": "767d030e47f160ac85c45ecd9cd72df05fa93a5306fc3c870aa5b6e8023468b2",
}
def digest(raw):
    return hashlib.sha256(raw).hexdigest()

def scopes(path):
    result = {}
    for line in path.read_text().splitlines():
        if line and not line.startswith("#"):
            coord, names = line.split("=", 1)
            for name in names.split(","):
                if name:
                    group = result.setdefault(name, set())
                    if coord != "empty":
                        group.add(coord)
    return result

def changes(a,b):
    old,new = scopes(a),scopes(b)
    require(old.keys()==new.keys(), "Lock scope set changed")
    return {s:{"removed":sorted(old[s]-new[s]),"added":sorted(new[s]-old[s])}
            for s in sorted(old) if old[s]!=new[s]}

def prepare(archive,out):
    require(archive.stat().st_size<=1024*1024 and digest(archive.read_bytes())==ZIP_SHA,"Unexpected archive")
    out.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(archive) as z:
        for name in [*MEMBERS,"release-inputs.json"]:
            member="_temp/codeql-candidate/"+name
            require(z.namelist().count(member)==1 and z.getinfo(member).file_size<2*1024*1024,"Unexpected member")
            raw=z.read(member)
            if name in MEMBERS:
                require(digest(raw)==MEMBERS[name],"Member digest mismatch "+name)
            (out/name).write_bytes(raw)
    old=inventory(META)
    new=inventory(out/"verification-metadata.xml")
    rows=json.loads((out/"added-artifacts.json").read_text())
    delta={(tuple(r["coordinate"]),r["artifact"]):[r["sha256"]] for r in rows}
    require(len(rows)==len(delta)==145 and not old.keys()&delta.keys() and new==old|delta,"Metadata delta differs")
    policy=lambda p:ET.canonicalize(ET.tostring(ET.parse(p).getroot().find("g:configuration",NS)),strip_text=True)
    require(policy(META)==policy(out/"verification-metadata.xml"),"Verification policy changed")
    proof={}
    for name in ("first-provenance.jsonl","second-provenance.jsonl"):
        for line in (out/name).read_text().splitlines():
            row=json.loads(line)
            k=(tuple(row["coordinate"]),row["artifact"])
            if k in delta and row["status"]=="match":
                require(row["expected"]==[row["actual"]]==delta[k] and k not in proof,"Invalid proof")
                proof[k]=row
    require(proof.keys()==delta.keys(),"Incomplete proof")
    (out/"provenance-delta.jsonl").write_text("".join(json.dumps(proof[k],sort_keys=True)+"\n" for k in sorted(proof)))
    osv=json.loads((out/"advisories.json").read_text())
    require(osv["inventory_count"]==len(osv["queried"])==73 and not osv["unresolved"] and not osv["unresolved_details"] and all(not r["matches"] for r in osv["queried"]),"Incomplete OSV")
    prior=json.loads((out/"release-inputs.json").read_text())
    require(len(prior)==47 and all(not r["failures"] for r in prior),"Incomplete prior report")
    for project in ("app","core"):
        diff=changes(Path(project+"/gradle.lockfile"),out/(project+".gradle.lockfile"))
        require(not any(s.startswith("_internal-unified-test-platform") for s in diff),"UTP scope changed")
        (out/(project+"-initial-lock-delta.json")).write_text(json.dumps(diff,indent=2)+"\n")
    print("Exact archive, 145 proofs, 73 OSV rows and unchanged locked UTP membership verified")

def finish(out):
    require(Path("core/gradle.lockfile").read_bytes()==(out/"core.gradle.lockfile").read_bytes(),"Core lock changed")
    require(META.read_bytes()==(out/"verification-metadata.xml").read_bytes(),"Verification XML changed")
    app=Path("app/gradle.lockfile")
    diff=changes(out/"app.gradle.lockfile",app)
    require(set(diff)<=SCOPES,"Unexpected lock scope changed")
    report=json.loads((out/"lock-completion.json").read_text())
    require({r["configuration"] for r in report}==SCOPES and all(not r["failures"] for r in report),"Scoped resolution incomplete")
    graph=json.loads((out/"resolved-graph.json").read_text())
    require(not graph["failures"],"Unresolved graph")
    known={c for c,_ in inventory(META)}
    require(all(tuple(c) in known for s in graph["configurations"].values() for c in s.get("coordinates",[])),"Unverified selected coordinate")
    (out/"app-final-lock-delta.json").write_text(json.dumps(diff,indent=2)+"\n")
    (out/"app.gradle.lockfile").write_bytes(app.read_bytes())
    summary={"resolved_scopes":len(graph["configurations"]),"excluded":graph["excluded"],"failures":graph["failures"],"scope_completion":report,"app_refreshed_scopes":sorted(diff),"selected_coordinates":len({tuple(c) for s in graph["configurations"].values() for c in s.get("coordinates",[])})}
    (out/"graph-summary.json").write_text(json.dumps(summary,indent=2)+"\n")
    print(json.dumps(summary))
    for name in ("verification-metadata.xml","app.gradle.lockfile","core.gradle.lockfile","added-artifacts.json","provenance-delta.jsonl","advisories.json","app-initial-lock-delta.json","core-initial-lock-delta.json","app-final-lock-delta.json","graph-summary.json"):
        raw=(out/name).read_bytes()
        encoded=base64.b64encode(raw).decode("ascii")
        print("FROZEN-START",name,len(raw),digest(raw),hashlib.sha1(b"blob "+str(len(raw)).encode()+b"\x00"+raw).hexdigest(),flush=True)
        for i,offset in enumerate(range(0,len(encoded),2048)):
            print("FROZEN-DATA",name,i,encoded[offset:offset+2048],flush=True)
        print("FROZEN-END",name,flush=True)

if __name__=="__main__":
    if sys.argv[1]=="prepare":
        prepare(Path(sys.argv[2]),Path(sys.argv[3]))
    elif sys.argv[1]=="finish":
        finish(Path(sys.argv[2]))
    else:
        raise ValueError("Unexpected mode")
