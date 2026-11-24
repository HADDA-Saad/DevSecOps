from pathlib import Path
p=Path('tmp/pdfs/ensias/main.tex')
s=p.read_text(encoding='utf8')
s=s.replace(r'\_',r'\_\allowbreak{}').replace('/api/',r'/api/\allowbreak{}').replace('products/',r'products/\allowbreak{}').replace('payments/',r'payments/\allowbreak{}')
p.write_text(s,encoding='utf8')
