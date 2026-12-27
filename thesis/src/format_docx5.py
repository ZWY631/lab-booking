
from docx import Document
from docx.shared import Pt, Cm, Emu
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_LINE_SPACING
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.oxml.ns import qn
from docx.oxml import OxmlElement
from PIL import Image
import copy

path = "/workspace/lab-booking/thesis/毕业论文-前五章.docx"
d = Document(path)

def set_fonts(style_or_run, east, ascii_font="Times New Roman", size=None, bold=None):
    rpr = style_or_run.element.get_or_add_rPr() if hasattr(style_or_run, "element") else None
    font = style_or_run.font
    font.name = ascii_font
    if size: font.size = Pt(size)
    if bold is not None: font.bold = bold
    rpr = font._element
    rf = rpr.find(qn("w:rFonts"))
    if rf is None:
        rf = OxmlElement("w:rFonts"); rpr.append(rf)
    rf.set(qn("w:ascii"), ascii_font)
    rf.set(qn("w:hAnsi"), ascii_font)
    rf.set(qn("w:eastAsia"), east)
    rf.set(qn("w:cs"), ascii_font)
    for a in ("w:asciiTheme","w:hAnsiTheme","w:eastAsiaTheme","w:cstheme"):
        if rf.get(qn(a)) is not None: del rf.attrib[qn(a)]

styles = d.styles

def get_style(styles, name):
    for s in styles:
        if s.name == name:
            return s
    raise KeyError(name)

# defaults
normal = get_style(styles, "Normal")
set_fonts(normal, "宋体", size=12)
pf = normal.paragraph_format
pf.line_spacing = 1.5

for sname in ["Body Text", "First Paragraph", "Compact"]:
    st = get_style(styles, sname)
    set_fonts(st, "宋体", size=12)
    st.paragraph_format.line_spacing = 1.5
    st.paragraph_format.space_before = Pt(0)
    st.paragraph_format.space_after = Pt(0)

h_conf = {"Heading 1": (16, WD_ALIGN_PARAGRAPH.CENTER, 18, 12),
          "Heading 2": (14, WD_ALIGN_PARAGRAPH.LEFT, 12, 6),
          "Heading 3": (12, WD_ALIGN_PARAGRAPH.LEFT, 8, 4)}
for sname, (sz, align, before, after) in h_conf.items():
    st = get_style(styles, sname)
    set_fonts(st, "黑体", ascii_font="Times New Roman", size=sz, bold=True)
    st.font.color.rgb = None
    rpr = st.font._element
    c = rpr.find(qn("w:color"))
    if c is not None:
        c.set(qn("w:val"), "000000")
        for a in ("w:themeColor","w:themeShade","w:themeTint"):
            if c.get(qn(a)) is not None: del c.attrib[qn(a)]
    st.paragraph_format.alignment = align
    st.paragraph_format.space_before = Pt(before)
    st.paragraph_format.space_after = Pt(after)
    st.paragraph_format.line_spacing = 1.5
    st.paragraph_format.first_line_indent = Pt(0)
    st.paragraph_format.keep_with_next = True

for sname, sz in [("Title", 22), ("Subtitle", 16)]:
    st = get_style(styles, sname)
    set_fonts(st, "黑体", size=sz, bold=True)
    st.paragraph_format.alignment = WD_ALIGN_PARAGRAPH.CENTER
    rpr = st.font._element
    c = rpr.find(qn("w:color"))
    if c is not None:
        c.set(qn("w:val"), "000000")

for sname in ["Caption", "Image Caption", "Table Caption"]:
    try:
        st = get_style(styles, sname)
    except KeyError:
        continue
    set_fonts(st, "宋体", size=10.5, bold=False)
    st.font.italic = False
    st.paragraph_format.alignment = WD_ALIGN_PARAGRAPH.CENTER
    st.paragraph_format.first_line_indent = Pt(0)

# page setup A4
for sec in d.sections:
    sec.page_width = Cm(21.0)
    sec.page_height = Cm(29.7)
    sec.top_margin = Cm(2.54)
    sec.bottom_margin = Cm(2.54)
    sec.left_margin = Cm(3.0)
    sec.right_margin = Cm(2.6)
    # page number footer
    footer = sec.footer
    footer.is_linked_to_previous = False
    p = footer.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = p.add_run()
    fld1 = OxmlElement("w:fldChar"); fld1.set(qn("w:fldCharType"), "begin")
    instr = OxmlElement("w:instrText"); instr.set(qn("xml:space"), "preserve"); instr.text = "PAGE"
    fld2 = OxmlElement("w:fldChar"); fld2.set(qn("w:fldCharType"), "end")
    run._r.append(fld1); run._r.append(instr); run._r.append(fld2)
    set_fonts(run, "宋体", size=10.5)

# paragraphs
for p in d.paragraphs:
    name = p.style.name
    txt = p.text.strip()
    if name in ("Body Text", "First Paragraph", "Normal", "Compact"):
        if txt.startswith("表") and len(txt) < 40:
            p.alignment = WD_ALIGN_PARAGRAPH.CENTER
            p.paragraph_format.first_line_indent = Pt(0)
            p.paragraph_format.keep_with_next = True
            p.paragraph_format.space_before = Pt(6)
            for r in p.runs:
                set_fonts(r, "宋体", size=10.5, bold=True)
        elif txt.startswith(">"):
            pass
        else:
            # quote note style? 
            p.paragraph_format.first_line_indent = Pt(24)
            p.paragraph_format.line_spacing = 1.5
    if name == "Block Text":
        for r in p.runs:
            set_fonts(r, "楷体", size=10.5)
        p.paragraph_format.first_line_indent = Pt(0)
    for r in p.runs:
        # ensure east asian font on runs that have direct formatting
        if name.startswith("Heading") or name in ("Title", "Subtitle"):
            set_fonts(r, "黑体", bold=True)
        elif "Caption" in name:
            set_fonts(r, "宋体", size=10.5)

# images: fit within content width/height
max_w = Cm(15.4)
max_h = Cm(19.5)
for shape in d.inline_shapes:
    w, h = shape.width, shape.height
    ratio = h / w
    new_w = min(w, max_w)
    new_h = int(new_w * ratio)
    if new_h > max_h:
        new_h = max_h
        new_w = int(new_h / ratio)
    shape.width = int(new_w)
    shape.height = int(new_h)

# center image paragraphs
for p in d.paragraphs:
    if p._p.findall(".//" + qn("w:drawing")):
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.first_line_indent = Pt(0)

# tables
def set_cell_border(tbl):
    tblPr = tbl._tbl.tblPr
    borders = tblPr.find(qn("w:tblBorders"))
    if borders is None:
        borders = OxmlElement("w:tblBorders"); tblPr.append(borders)
    for edge in ("top","left","bottom","right","insideH","insideV"):
        el = borders.find(qn(f"w:{edge}"))
        if el is None:
            el = OxmlElement(f"w:{edge}"); borders.append(el)
        el.set(qn("w:val"), "single")
        el.set(qn("w:sz"), "4")
        el.set(qn("w:space"), "0")
        el.set(qn("w:color"), "000000")

for tbl in d.tables:
    tbl.alignment = WD_TABLE_ALIGNMENT.CENTER
    set_cell_border(tbl)
    tbl.autofit = True
    for ri, row in enumerate(tbl.rows):
        for cell in row.cells:
            for p in cell.paragraphs:
                p.paragraph_format.first_line_indent = Pt(0)
                p.paragraph_format.line_spacing = 1.15
                p.paragraph_format.space_before = Pt(1)
                p.paragraph_format.space_after = Pt(1)
                for r in p.runs:
                    set_fonts(r, "宋体", size=10.5, bold=(ri == 0))
        if ri == 0:
            trPr = row._tr.get_or_add_trPr()
            th = OxmlElement("w:tblHeader"); th.set(qn("w:val"), "true"); trPr.append(th)
            for cell in row.cells:
                tcPr = cell._tc.get_or_add_tcPr()
                shd = OxmlElement("w:shd")
                shd.set(qn("w:val"), "clear"); shd.set(qn("w:color"), "auto"); shd.set(qn("w:fill"), "EDEDED")
                tcPr.append(shd)

d.save(path)
print("formatted")
