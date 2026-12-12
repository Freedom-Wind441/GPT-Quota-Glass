"""Legacy host fixtures consume the real extracted page bodies, never facade-only copies."""
from pathlib import Path
import re

def end_block(text, pos):
    depth=0;quote=None;escape=False;i=pos
    while i<len(text):
        c=text[i]
        if quote:
            if escape:escape=False
            elif c=='\\':escape=True
            elif c==quote:quote=None
        elif text.startswith('//',i):
            i=text.find('\n',i)
            if i<0:return len(text)
        elif text.startswith('/*',i):
            i=text.find('*/',i+2)+1
        elif c in '\"\'':quote=c
        elif c=='{':depth+=1
        elif c=='}':
            depth-=1
            if depth==0:return i+1
        i+=1
    raise ValueError('unbalanced Java block')

def source_text(path, *args, **kwargs):
    path=Path(path);text=path.read_text(encoding='utf-8')
    if path.name!='MainActivity.java' or 'src/com/shwan/quotaglass' not in str(path):return text
    for page in ['HomePage','SettingsPage','WizardPage','AccountPage','PageUi']:
        body=(path.parent/(page+'.java')).read_text(encoding='utf-8')
        pattern=r'(?m)^    static ([\w<>\[\].]+) (\w+)\(\s*MainActivity activityHost\s*(?:,\s*)?([^)]*)\)\s*\{'
        for method in re.finditer(pattern,body):
            name=method.group(2);begin=method.end()-1;end=end_block(body,begin)
            code=body[begin:end].replace('activityHost.','')
            code=re.sub(r'\bactivityHost\b','this',code)
            params=re.sub(r'\s+',' ',method.group(3)).strip()
            declaration=method.group(1)+' '+name+'('+params+') '+code
            facade=re.compile(r'(?m)^    (?:private |public |protected )?'+re.escape(method.group(1))+r' '+re.escape(name)+r'\([^)]*\)\s*\{\s*(?:return\s+)?'+page+r'\.'+name+r'\(this[^;]*;\s*\}')
            text=facade.sub(lambda found: '    '+declaration if re.sub(r'\s+',' ',re.search(r'\(([^)]*)\)',found.group()).group(1)).strip()==params else found.group(),text)
    return text
