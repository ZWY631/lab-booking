
from pathlib import Path
import re
secrets=[]
for line in Path("/workspace/lab-booking/.db-credentials").read_text(encoding="utf-8").splitlines():
    if "=" in line:
        k,v=line.split("=",1)
        if "pass" in k.lower() and v.strip():
            secrets.append(("cred", k.strip(), v.strip()))
for src in [Path("/workspace/lab-booking/frontend/README.md"), Path("/workspace/lab-booking/backend/README.md")]:
    for line in src.read_text(encoding="utf-8").splitlines():
        if "密码" in line:
            for tok in re.findall(r"`([^`]+)`", line):
                if tok and " " not in tok and len(tok)>=6:
                    secrets.append(("readme", src.name, tok))
yml=Path("/workspace/lab-booking/backend/src/main/resources/application.yml").read_text(encoding="utf-8")
for line in yml.splitlines():
    if "password" in line.lower() and ":" in line:
        val=line.split(":",1)[1].strip().strip('"').strip("'")
        if val and not val.startswith("$"):
            secrets.append(("yml", "password", val))
md=Path("/workspace/lab-booking/thesis/毕业论文-全文.md").read_text(encoding="utf-8")
old=Path("/workspace/lab-booking/thesis/src/全文-致谢前.md").read_text(encoding="utf-8")
for kind, name, val in secrets:
    if val in md:
        i=md.find(val)
        ctx=md[max(0,i-40):i+len(val)+40].replace(val, "<MATCH>").replace("\n"," ")
        print("hit", kind, name, "len", len(val), "envref", val.startswith("$"), "in_old", val in old)
        print("context:", ctx)
print("done", len(secrets))
