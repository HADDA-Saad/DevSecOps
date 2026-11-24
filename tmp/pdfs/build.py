from pathlib import Path
import re
p=Path('tmp/pdfs/ensias')
s=Path('docs/RAPPORT.md').read_text(encoding='utf8').split('## Une commande',1)[1]
s='## Une commande'+s
s=s.replace('**Conclusion.**','## Conclusion\n\n')
s=s.replace('| Modèle |','### Modèles d’autorisation\n\n| Modèle |')
s=s.replace('**Utilisateurs.**','### Identités humaines et techniques\n\n')
s=s.replace('### Notions Keycloak utilisées','### Vocabulaire du realm')
s=s.replace('### Paramètres de déploiement','### Configuration du déploiement')
s=re.sub(r'```text.*?```','Le client appelle Order sur le port 8080. Order appelle Inventory (8082) et Payment (8083). Chaque service dispose de sa propre base. Keycloak publie les clés de vérification et délivre les jetons sur le port hôte 8180.',s,flags=re.S)
s=s.replace('## Une commande','## Architecture de Secure Shop\n\nLe sujet impose une application Java dans laquelle trois microservices collaborent pour traiter une requête. Dans Secure Shop, la même commande exige deux identités distinctes : celle de la personne qui achète et celle du service qui agit sur le stock et le paiement. Comment donner à chacune les droits nécessaires et vérifier leur portée à chaque appel ?\n\n### Une commande')
def fmt(t):
 for a,b in [('&',r'\&'),('_',r'\_'),('%',r'\%'),('#',r'\#'),('$',r'\$'),('{',r'\{'),('}',r'\}'),('→',r'\ensuremath{\rightarrow}'),('> ',r'\ensuremath{>} ')]:t=t.replace(a,b)
 t=re.sub(r'\*\*(.*?)\*\*',r'\\textbf{\1}',t)
 t=re.sub(r'`(.*?)`',r'\\texttt{\1}',t)
 return re.sub(r'\[(.*?)\]\((.*?)\)',r'\\href{\2}{\1}',t)
out=[r'''\documentclass{rapportENSIAS}
\usepackage{longtable,array}
\setlength{\parskip}{0.55em}
\setlength{\parindent}{0pt}
\setlength{\emergencystretch}{3em}
\begin{document}
\UE{3A Génie logiciel}
\sujet{Ingénierie des systèmes sécurisés}
\titre{Secure Shop\\ Authentification et autorisation interservices}
\eleves{Youssef \textsc{Ben Omar}\\Saad \textsc{Hadda}}
\date{24 novembre 2026}
\renewcommand{\today}{24 novembre 2026}
\fairemarges
\fairepagedegarde
\lfoot{3A GL}\cfoot{Secure Shop}
\tabledematieres''']
cls=(p/'rapportENSIAS.cls').read_text(encoding='utf8')
cls=re.sub(r"\\emph\{\\textbf\{Enseignant :\}\}.*?\\enseignant \\\\",lambda m:r'\emph{\textbf{Année universitaire}} \\ 2026--2027',cls,flags=re.S)
(p/'rapportENSIAS.cls').write_text(cls,encoding='utf8')
lines=iter(s.splitlines())
for l in lines:
 if l.startswith('## '): out.append(r'\clearpage\section{'+fmt(l[3:])+'}')
 elif l.startswith('### '): out.append(r'\subsection{'+fmt(l[4:])+'}')
 elif l.startswith('|'):
  rows=[l]
  for k in lines:
   if not k.startswith('|'): break
   if not k.startswith('|---'):rows.append(k)
  n=l.count('|')-1
  widths={2:[.35,.59],3:[.23,.32,.36],5:[.06,.28,.19,.16,.16]}[n]
  out.append(r'{\small\raggedright\renewcommand{\arraystretch}{1.24}\begin{longtable}{@{}'+''.join(r'>{\raggedright\arraybackslash}p{'+str(x)+r'\linewidth}' for x in widths)+'@{}}')
  for i,row in enumerate(rows):
   cells=[fmt(x.strip()) for x in row.strip('|').split('|')]
   out.append(' & '.join(cells)+r' \\'+(r'\hline\endhead' if i==0 else ''))
  out.append(r'\end{longtable}}')
 elif l.startswith('!['):
  m=re.match(r'!\[(.*?)\]\((.*?)\)',l);out.append(r'\begin{figure}[H]\centering\includegraphics[width=.96\linewidth,height=.34\textheight,keepaspectratio]{'+m[2]+r'}\caption{'+fmt(m[1])+r'}\end{figure}')
 elif l.startswith('```'):
  out.append(r'{\footnotesize\begin{verbatim}')
  for k in lines:
   if k.startswith('```'):break
   out.append(k.split('          //')[0])
  out.append(r'\end{verbatim}}')
 elif l!='---': out.append(fmt(l))
out.append(r'\end{document}')
(p/'main.tex').write_text('\n'.join(out),encoding='utf8')
