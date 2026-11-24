from pathlib import Path
p=Path('tmp/pdfs/ensias/main.tex')
s=p.read_text(encoding='utf8')
s=s.replace(r'\clearpage\section{Installation et reproduction}',r'''\subsection{Application aux routes métier}
\begin{longtable}{@{}p{.26\linewidth}p{.32\linewidth}p{.33\linewidth}@{}}
Opération & Identité autorisée & Justification \\ \hline\endhead
Créer une commande & Client ou administrateur & Order associe la commande au sujet authentifié. \\
Lister les commandes & Administrateur & La liste couvre plusieurs propriétaires. \\
Lire une commande & Propriétaire ou administrateur & La décision dépend de la commande demandée. \\
Réserver ou libérer du stock & Compte doté de \texttt{stock-write} & La modification des quantités accompagne le traitement de la commande. \\
Créer un paiement & Compte doté de \texttt{payment-create} & Order transmet le paiement au service compétent. \\
Consulter un paiement & Administrateur ou compte doté de \texttt{payment-read} & Le droit de création et le droit de consultation sont attribués séparément. \\
\end{longtable}
Le cas de Carol illustre la portée du contrôle de propriété. Son jeton lui donne le même rôle que celui d’Alice. Pour décider si Carol peut lire une commande précise, Order doit donc consulter le propriétaire enregistré. Une réponse identique pour une commande absente et pour celle d’un autre client évite de révéler son existence par le code HTTP.

\clearpage\section{Installation et reproduction}''')
s=s.replace(r'\end{document}',r'''La sélection du mécanisme dépend enfin du délai pendant lequel une autorisation peut rester valable. Dans cette démonstration, la vérification locale permet à une commande d’aboutir pendant une interruption brève de Keycloak lorsque les jetons et les clés nécessaires sont déjà en cache. Si le cahier des charges imposait un retrait immédiat des droits, cette même propriété deviendrait une limite.

Sur le plan métier, la restitution du stock après un refus de paiement couvre un échec prévu. Une interruption entre deux appels laisse ouverte la question de la reprise. Pour faire évoluer la boutique, deux travaux seraient donc prioritaires : protéger les jetons en transit et permettre une reprise idempotente des opérations de réservation et de paiement.

\subsection*{Références}
\begin{itemize}
\item ENSIAS, \emph{Projet Ingénierie des Systèmes Sécurisés : Authentification et autorisation interservices}, sujet de 3A GL, 2026--2027.
\item NIST, \emph{Zero Trust Architecture}, SP 800-207. \url{https://doi.org/10.6028/NIST.SP.800-207}
\item IETF, \emph{Best Current Practice for OAuth 2.0 Security}, RFC 9700, section 2.4. \url{https://www.rfc-editor.org/rfc/rfc9700}
\item Spring Security, \emph{OAuth 2.0 Resource Server JWT}. \url{https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html}
\item Keycloak, \emph{Server Administration Guide}. \url{https://www.keycloak.org/docs/latest/server_admin/}
\end{itemize}
\end{document}''')
p.write_text(s,encoding='utf8')
