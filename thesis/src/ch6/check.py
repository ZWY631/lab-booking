
from pathlib import Path
import zipfile, re, subprocess
root = Path("/workspace/lab-booking/thesis")
cred = Path("/workspace/lab-booking/.db-credentials").read_text(encoding="utf-8")
secrets=set()
for line in cred.splitlines():
    if "=" in line:
        k,v=line.split("=",1)
        if "pass" in k.lower() and v.strip():
            secrets.add(v.strip())
front = Path("/workspace/lab-booking/frontend/README.md").read_text(encoding="utf-8")
m = re.search(r"演示密码[^\n]*", front)
# collect backtick tokens on demo password lines without printing
for line in front.splitlines() + Path("/workspace/lab-booking/backend/README.md").read_text(encoding="utf-8").splitlines():
    if "密码" in line:
        for tok in re.findall(r"`([^`]+)`", line):
            if tok and not tok.startswith("{") and " " not in tok and len(tok) >= 6:
                secrets.add(tok)
files = ["毕业论文-前六章.md","源代码说明.md","部署说明.md","毕业论文-前六章.docx","源代码说明.docx","部署说明.docx"]
for f in files:
    p = root / f
    if f.endswith(".docx"):
        text = zipfile.ZipFile(p).read("word/document.xml").decode("utf-8")
    else:
        text = p.read_text(encoding="utf-8")
    hits = sum(1 for s in secrets if s and s in text)
    print(f, "secret_hits", hits)
print("tracked_secrets", len(secrets))
