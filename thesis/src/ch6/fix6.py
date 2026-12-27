
from docx import Document
from docx.oxml.ns import qn
d = Document("/workspace/lab-booking/thesis/毕业论文-前六章.docx")
for s in d.styles:
    if s.name in ("Title", "Subtitle"):
        rpr = s.element.find(qn("w:rPr"))
        if rpr is None: continue
        c = rpr.find(qn("w:color"))
        if c is None: continue
        c.set(qn("w:val"), "000000")
        for a in ("w:themeColor", "w:themeShade", "w:themeTint"):
            if c.get(qn(a)) is not None:
                del c.attrib[qn(a)]
        print("fixed", s.name)
d.save("/workspace/lab-booking/thesis/毕业论文-前六章.docx")
