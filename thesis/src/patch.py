
p = "/workspace/lab-booking/thesis/src/format_docx.py"
s = open(p, encoding="utf-8").read()
helper = '''
def get_style(styles, name):
    for s in styles:
        if s.name == name:
            return s
    raise KeyError(name)
'''
if "def get_style" not in s:
    s = s.replace("styles = d.styles", "styles = d.styles\n" + helper)
s = s.replace("styles[sname]", "get_style(styles, sname)")
s = s.replace('normal = styles["Normal"]', 'normal = get_style(styles, "Normal")')
open(p, "w", encoding="utf-8").write(s)
print("patched")
