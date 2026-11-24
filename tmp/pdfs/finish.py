from pathlib import Path
import re
p=Path('rapportENSIAS.cls')
s=p.read_text(encoding='utf8').replace('0.5\\textwidth]{logos','0.34\\textwidth]{logos').replace(r'\vspace{1.5cm}',r'\vspace{0.7cm}').replace(r'\end{minipage}\\[2cm]',r'\end{minipage}\par')
p.write_text(s,encoding='utf8')
p=Path('main.tex')
s=p.read_text(encoding='utf8')
s=re.sub(r'^(\d+\. .+)$',lambda m:m[1]+r'\par',s,flags=re.M)
for heading in ['Choisir les mécanismes','Configuration de l’identité','Décision prise par chaque service','Installation et reproduction']:
 s=s.replace(r'\clearpage\section{'+heading,r'\section{'+heading)
p.write_text(s,encoding='utf8')
