#!/usr/bin/env python3
"""Extract existing EN/PL source text and localization metadata; does not translate or freeze content."""
from pathlib import Path
import hashlib,json,re,xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parents[1]

def strings(locale):
    folder='values' if locale=='en' else 'values-pl'
    return {s.get('name'):''.join(s.itertext()).replace("\\'", "'") for s in ET.parse(ROOT/f'app/src/main/res/{folder}/strings.xml').getroot() if s.tag=='string'}
def extract(locale):
    s=strings(locale)
    def text(key):return s[key].replace('%1$s','Daniel Karski' if key=='terms_liability' else 'Unfurling').replace('%2$s','daniel.karski5q@gmail.com')
    docs={}
    for name,title,parts in [('PRIVACY_POLICY',s['about_privacy'],[('privacy_offline_title','privacy_offline'),('privacy_data_title','privacy_data'),('privacy_permissions_title','privacy_permissions'),('privacy_links_title','privacy_links')]),('TERMS_OF_USE',s['about_terms'],[('terms_free_title','terms_free'),('terms_liability_title','terms_liability'),('about_legal','legal_notes')])]:
        docs[name]='# Unfurling — '+title+'\n\n'+ '\n\n'.join('## '+s[h]+'\n\n'+text(k) for h,k in parts)+'\n'
    return docs

def main():
    target=ROOT/'docs/i18n';target.mkdir(exist_ok=True)
    src=ROOT/'app/src/main/java/dev/dkarski/unfurling/data/AppLanguage.kt'
    rows=json.loads((target/'languages.json').read_text())
    if len(rows)!=63 or len({x['tag'] for x in rows})!=63:raise SystemExit('Invalid planned language manifest')
    active=set(re.findall(r'AppLanguage\("([^\"]+)"',src.read_text()))
    for row in rows:row['currentlyAvailable']=row['tag'] in active
    (target/'languages.json').write_text(json.dumps(rows,ensure_ascii=False,indent=2)+'\n')
    for name,text in extract('en').items():(ROOT/'docs'/f'{name}.md').write_text(text)
    hashes={locale:{key:hashlib.sha256(value.encode()).hexdigest() for key,value in strings(locale).items()} for locale in ['en','pl']}
    (target/'source-hashes.json').write_text(json.dumps({'state':'pre-freeze source snapshot; not Content Freeze or authorization to translate','hashes':hashes},indent=2)+'\n')
    print('PASS source extraction EN/PL and existing63-language manifest; no translations created')
if __name__=='__main__':main()
