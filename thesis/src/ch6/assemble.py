
from pathlib import Path
root = Path("/workspace/lab-booking/thesis")
base = (root / "毕业论文-前五章.md").read_text(encoding="utf-8")
ch6 = (root / "src/ch6/chapter6.md").read_text(encoding="utf-8")
old_note = "第6章系统详细设计与实现、第7章系统测试待系统实现和测试完成后撰写。"
new_note = "第6章系统详细设计与实现已依据实际代码撰写。第7章系统测试待正式测试记录形成后再撰写。"
assert old_note in base
base = base.replace(old_note, new_note)
base = base.replace('subtitle: "毕业论文（前五章稿）"', 'subtitle: "毕业论文（前六章稿）"')
old_org = "第6章 系统详细设计与实现。待系统实现完成后撰写。"
new_org = "第6章 系统详细设计与实现。说明开发环境、各功能模块的详细设计与实现，以及前端页面实现。"
assert old_org in base
base = base.replace(old_org, new_org)
marker = "# 参考文献"
assert base.count(marker) == 1
base = base.replace(marker, ch6.strip() + "\n\n" + marker)
(root / "毕业论文-前六章.md").write_text(base, encoding="utf-8")
print("assembled")
