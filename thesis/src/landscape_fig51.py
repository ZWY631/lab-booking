
from docx import Document
from docx.oxml.ns import qn
from docx.oxml import OxmlElement
from copy import deepcopy
from docx.shared import Cm, Emu

path = "/workspace/lab-booking/thesis/毕业论文-前五章.docx"
d = Document(path)
body = d.element.body
base = body.find(qn("w:sectPr"))

def make_sect(orient):
    sect = deepcopy(base)
    pgSz = sect.find(qn("w:pgSz"))
    if orient == "landscape":
        pgSz.set(qn("w:w"), "16838")
        pgSz.set(qn("w:h"), "11906")
        pgSz.set(qn("w:orient"), "landscape")
        mar = sect.find(qn("w:pgMar"))
        mar.set(qn("w:top"), "850")
        mar.set(qn("w:bottom"), "850")
        mar.set(qn("w:left"), "850")
        mar.set(qn("w:right"), "850")
    else:
        pgSz.set(qn("w:w"), "11906")
        pgSz.set(qn("w:h"), "16838")
        if qn("w:orient") in pgSz.attrib:
            del pgSz.attrib[qn("w:orient")]
    typ = sect.find(qn("w:type"))
    if typ is None:
        typ = OxmlElement("w:type")
        sect.insert(0, typ)
    typ.set(qn("w:val"), "nextPage")
    return sect

paras = d.paragraphs
idx_intro = None
idx_a = None
idx_b = None
for i, p in enumerate(paras):
    if p.text.startswith("系统的E-R图如图5-1所示"):
        idx_intro = i
    if p.text.startswith("图5-1（a）"):
        idx_a = i
    if p.text.startswith("图5-1（b）"):
        idx_b = i
print("idx", idx_intro, idx_a, idx_b)
assert idx_intro and idx_a and idx_b

# image paragraphs are immediately before captions
img_a = paras[idx_a - 1]
img_b = paras[idx_b - 1]
print("img a drawing", bool(img_a._p.findall(".//" + qn("w:drawing"))), "img b", bool(img_b._p.findall(".//" + qn("w:drawing"))))

def attach_sect(paragraph, sect):
    pPr = paragraph._p.get_or_add_pPr()
    old = pPr.find(qn("w:sectPr"))
    if old is not None:
        pPr.remove(old)
    pPr.append(sect)

# end portrait section at intro paragraph, so figures start on next page
attach_sect(paras[idx_intro], make_sect("portrait"))
# end landscape section at caption b
attach_sect(paras[idx_b], make_sect("landscape"))

# size images to landscape content area
# landscape width 16838 twips = 29.7 cm, margins 850 twips = 1.5 cm each => 26.7 cm
# height 11906 twips = 21.0 cm, margins 1.5*2, caption ~0.8, maybe two figures? each figure on its own page if large
max_w = Cm(26.2)
max_h = Cm(16.6)
for shape in d.inline_shapes:
    pass

# identify drawings in img paragraphs
from docx.oxml.ns import qn as qn2

def resize_paragraph_image(paragraph, max_w, max_h):
    for ext in paragraph._p.findall(".//" + qn("wp:extent")):
        cx = int(ext.get("cx"))
        cy = int(ext.get("cy"))
        ratio = cy / cx
        new_w = int(max_w)
        new_h = int(new_w * ratio)
        if new_h > int(max_h):
            new_h = int(max_h)
            new_w = int(new_h / ratio)
        ext.set("cx", str(new_w))
        ext.set("cy", str(new_h))
        for ext2 in paragraph._p.findall(".//" + qn("a:ext")):
            ext2.set("cx", str(new_w))
            ext2.set("cy", str(new_h))
        print("resized", cx, cy, "->", new_w, new_h)

resize_paragraph_image(img_a, max_w, max_h)
resize_paragraph_image(img_b, max_w, max_h)

d.save(path)
print("saved")
