# Authentification et autorisation interservices

**Ingénierie des Systèmes Sécurisés · 3A GL · 2026–2027**

**Binôme :** Youssef Ben Omar · Saad Hadda

## Une commande, trois décisions de confiance

Alice commande deux ordinateurs. Order doit identifier Alice et vérifier son droit de commander. Inventory doit reconnaître le service qui réserve les articles. Payment doit vérifier le droit de créer un paiement, même si l’appel provient du réseau privé. Une adresse IP interne ne donne aucun de ces droits. Cette application illustre le principe Zero Trust décrit dans [NIST SP 800-207](https://csrc.nist.gov/pubs/sp/800/207/final).

| Composant | Responsabilité | Données conservées |
|---|---|---|
| Keycloak | Authentifier, attribuer rôles et audiences, signer les jetons, publier les clés publiques | Realm, comptes, secrets et clés dans PostgreSQL |
| Order | Autoriser le client, enregistrer le propriétaire, orchestrer la réservation et le paiement | Commandes et identifiants de propriétaire |
| Inventory | Valider le jeton destiné au stock, consulter, réserver ou libérer les articles | Catalogue et quantités |
| Payment | Autoriser la création ou la lecture d’un paiement, simuler son acceptation | Paiements et références de commande |

### Parcours d’une commande

1. Alice obtient un JWT d’accès destiné à Order. Order vérifie sa signature, son émetteur, ses dates, son audience et son rôle. Le service enregistre le sujet signé comme propriétaire.
2. Order s’authentifie auprès de Keycloak par **Client Credentials**. Il demande un jeton pour Inventory, puis appelle la disponibilité et la réservation par Feign.
3. Un autre enregistrement OAuth fournit un jeton pour Payment. Un paiement accepté confirme la commande. Si le montant dépasse 5 000, Payment refuse et Order demande à Inventory de restituer le stock.
4. Les clés publiques et les jetons de service sont mis en cache. Chaque cible valide localement le jeton reçu. Inventory et Payment voient le compte de service d’Order, ce qui limite la traçabilité individuelle en aval.

### Architecture d’ensemble

```text
Postman ── jeton utilisateur ──► Order (8080) ────────────────► order-db
                                  ├─ jeton Inventory ─► Inventory (8082) ─► inventory-db
                                  └─ jeton Payment ───► Payment (8083) ───► payment-db

Postman et Order ── demandes de jetons ─► Keycloak (8180 côté hôte) ─► keycloak-db
Order, Inventory et Payment ◄── clés publiques du realm secure-shop ── Keycloak
```

| Composant | Rôle OAuth 2.0 | Ce qui est codé |
|---|---|---|
| Keycloak | Serveur d'autorisation | Rien : configuré par le fichier `realm-export.json` |
| Postman | Client (utilisateurs de test) | Rien |
| Order | Serveur de ressources **et** client | Configuration Spring Security, intercepteurs Feign |
| Inventory, Payment | Serveurs de ressources | Configuration Spring Security |

**Pile utilisée.** Java 17, Spring Boot 4.2.0, Spring Cloud OpenFeign, Spring Security, Keycloak 26.8.2 et PostgreSQL 16. Les trois modules Maven restent indépendants.

---

## Choisir les mécanismes

L’authentification établit l’identité du demandeur. L’autorisation détermine ses opérations permises. OAuth organise la délivrance et l’utilisation des jetons, JWT en définit ici le format signé et OIDC fournit la couche d’identité. Les API consomment des jetons d’accès.

| Mécanisme | Avantage dans cette boutique | Coût ou limite déterminante |
|---|---|---|
| Client Credentials et JWT signé | Identité propre à Order, durée courte, vérification locale, destinataire explicite | Rotation du secret et des clés. Un jeton volé reste utilisable jusqu’à expiration |
| Jeton opaque et introspection | État et révocation consultables auprès de l’émetteur | Dépendance réseau à chaque décision, ou délai de révocation si la réponse est mise en cache |
| mTLS | Authentification réciproque et chiffrement du canal. Un maillage peut automatiser les certificats | Déploiement d’une PKI et renouvellement des certificats. Les droits métier exigent une politique complémentaire |
| Clé API | Intégration simple pour un petit nombre de partenaires | Distribution, rotation et attribution de droits fins à mettre en œuvre. Une clé statique volée peut durer longtemps |
| Échange de jetons | Préserve l’identité de l’utilisateur avec délégation et audience réduite | Politiques de délégation, configuration et audit plus complexes |

| Modèle | Décision illustrée | Critère de choix |
|---|---|---|
| RBAC | Le compte d’Order peut créer un paiement. Bob peut en lire un | Les rôles sont simples à inventorier et à auditer. Multiplier les exceptions multiplie les rôles |
| ABAC | Autoriser si le sujet du jeton correspond au propriétaire de la commande | Adapté à une règle dépendant d’une donnée métier. La fiabilité de l’attribut et l’emplacement du contrôle deviennent critiques |
| PBAC | Un moteur tel qu’OPA ou Cedar pourrait décider selon un plafond et un contexte | Pertinent si les règles changent souvent et nécessitent un audit central. La disponibilité et la latence du moteur entrent dans le budget |
| ReBAC | Une équipe pourrait partager les commandes d’une organisation | OpenFGA ou SpiceDB modélisent ces relations. Leur synchronisation et leurs requêtes ajoutent un coût pour trois services |

**Choix retenu.** Le nombre de rôles est faible, les règles de service sont stables et la réservation appelle plusieurs API. Un JWT signé de cinq minutes réduit les appels à l’émetteur. RBAC exprime les droits techniques. Le contrôle de propriété complète RBAC pour distinguer deux clients ayant le même rôle. Pour un besoin de révocation immédiate, l’introspection mérite un nouvel arbitrage.

---

## Configuration de l’identité

Le fichier `keycloak/realm-export.json` définit les utilisateurs, rôles, clients et mappers du realm `secure-shop`. Les clients Inventory et Payment identifient des destinataires et portent leurs rôles. Le client confidentiel Order dispose d’un compte de service et des rôles `stock-read`, `stock-write` et `payment-create`. Le compte témoin `rogue-service` reçoit une audience valide sans rôle métier. Il permet de tester un refus d’autorisation après authentification.

![Clients enregistrés dans la console Keycloak du projet](figures/clients.png)

Chaque scope facultatif (`order-access`, `inventory-access` ou `payment-access`) ajoute son audience. Les mappers des rôles et de l’audience sont indépendants. Le mapper de résolution automatique des audiences est absent, ce qui évite d’ajouter tous les clients qui portent des rôles. Un jeton d’Order peut présenter les listes de rôles des deux services. Chaque API exige sa propre audience et interprète seulement ses propres rôles client.

### Notions Keycloak utilisées

| Notion | Définition dans ce projet |
|---|---|
| **Realm** | Espace isolé de Keycloak. `secure-shop` contient tous les comptes, clients et rôles. Un jeton d'un autre realm est refusé (contrôle de `iss`). |
| **Client** | Application qui dialogue avec Keycloak : `order-service`, `postman-client`, `rogue-service`. `inventory-service` et `payment-service` n'existent que pour porter leurs rôles et servir d'audience. |
| **Rôle de realm** | Rôle global décrivant une personne : `customer`, `admin`. Dans le jeton : `realm_access.roles`. |
| **Rôle de client** | Droit propre à un service : `stock-read`, `stock-write` (Inventory), `payment-create`, `payment-read` (Payment). Dans le jeton : `resource_access.<service>.roles`. |
| **Compte de service** | Utilisateur technique créé pour un client confidentiel ; c'est lui qui reçoit les rôles du service (`service-account-order-service`). |
| **Scope client (audience)** | `order-access`, `inventory-access`, `payment-access` : chacun ajoute l'audience d'**un seul** service au jeton. |
| **Audience (`aud`)** | Service auquel le jeton est destiné. Un service refuse tout jeton dont `aud` ne le contient pas. |
| **Émetteur (`iss`)** | URL du realm qui a signé le jeton : `http://localhost:8180/realms/secure-shop`. |
| **JWKS** | Adresse publiant les clés **publiques** de Keycloak. Les services vérifient les signatures avec elles ; la clé privée ne quitte jamais Keycloak. |
| **Client Credentials** | Flux OAuth 2.0 où un service s'authentifie avec son identifiant et son secret pour obtenir un jeton. |

**Utilisateurs.** Alice et Carol ont le rôle de realm `customer`. Bob a le rôle `admin`. Le client public Postman active le flux mot de passe pour reproduire les tests locaux. Ce flux expose le mot de passe de l’utilisateur au client. Pour une application interactive, utiliser le code d’autorisation avec PKCE et désactiver les accès directs. La recommandation de sécurité actuelle exclut le flux mot de passe. [RFC 9700, section 2.4](https://www.rfc-editor.org/rfc/rfc9700.html#section-2.4)

### Anatomie des jetons d’accès

Extraits de deux jetons observés dans la pile, avec identifiants omis :

```jsonc
// Jeton d'Alice destiné à Order (scope=order-access)
{
  "iss": "http://localhost:8180/realms/secure-shop",
  "aud": "order-service",
  "azp": "postman-client",          // client qui a demandé le jeton
  "sub": "<identifiant d'Alice>",    // devient ownerId de la commande
  "preferred_username": "alice",
  "realm_access": { "roles": ["customer"] },
  "exp": "<iat + 300 s>"
}

// Jeton d'Order destiné à Inventory (scope=inventory-access)
{
  "iss": "http://localhost:8180/realms/secure-shop",
  "aud": "inventory-service",       // une seule audience : rejeté par Payment
  "azp": "order-service",
  "preferred_username": "service-account-order-service",
  "resource_access": {
    "inventory-service": { "roles": ["stock-read", "stock-write"] },
    "payment-service":   { "roles": ["payment-create"] }
  }
}
```

Chaque service ne lit que **sa propre** entrée de `resource_access`, et seulement si l'audience est la sienne. La présence des rôles de Payment dans un jeton destiné à Inventory est donc sans effet : Payment rejetterait ce jeton (audience incorrecte) et Inventory ignore ces rôles.

---

## Décision prise par chaque service

1. Signature valide (clé publique de Keycloak) ? Sinon **401**.
2. Sujet présent et jeton non expiré ? Sinon **401**.
3. Émetteur = notre realm ? Sinon **401**.
4. Audience contenant ce service ? Sinon **401**.
5. Le rôle exigé par la route est-il présent ? Sinon **403**.
6. Pour `GET /api/orders/{id}` : le `sub` du jeton est-il le propriétaire (ou le rôle `admin`) ? Sinon **404**, comme pour une commande absente.

Règle générale : **401** = identité non établie pour ce service ; **403** = identité établie, droit insuffisant. Toute route sans règle explicite est refusée.

Le filtre Bearer de Spring Security délègue la vérification à `NimbusJwtDecoder`. Sa source JWKS est l’URL interne de Keycloak. La valeur attendue de `iss` reste l’URL publique. Cette séparation évite qu’un conteneur tente de joindre Keycloak sur sa propre interface localhost. Les clés publiques permettent de vérifier les signatures sans distribuer la clé privée aux applications. [Spring Security, JWT Resource Server](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html)

![Champs sélectionnés d’un jeton de service obtenu sur la stack](figures/claims.png)

Les trois configurations convertissent les rôles en autorités Spring. Toute route sans règle explicite est refusée. Pour une lecture de commande, Order charge l’objet puis compare `ownerId` au `sub` signé. Un administrateur peut consulter une commande ancienne dont le propriétaire est inconnu. Le DTO de création accepte uniquement le produit et la quantité.

---

## Installation et reproduction

1. Extraire l’archive et ouvrir le POM racine dans IntelliJ. Les trois modules ciblent Java 17. Docker Compose exécute l’ensemble des services et des bases.
2. Conserver le fichier `.env` local. Pour une première installation, copier `.env.example` vers `.env` et renseigner chaque champ vide avec une valeur secrète distincte.
3. Lancer `docker compose config --quiet`, puis `docker compose up -d --build`. Les quatre bases restent privées. Les API écoutent sur la boucle locale aux ports 8080, 8082 et 8083. La console Keycloak est accessible sur le port 8180.
4. À la première initialisation, Keycloak importe le realm. Ouvrir la console, sélectionner `secure-shop` et contrôler les clients, les rôles et les comptes. Les imports suivants préservent le realm déjà présent. Le [guide d’administration Keycloak](https://www.keycloak.org/docs/latest/server_admin/) décrit les réglages des clients et des scopes.
5. Lancer `mvn -q test`, puis la collection Postman avec l’environnement local. Le README détaille les commandes, les comptes, la matrice des routes et le diagnostic des erreurs. Pour T25, présenter le même jeton à Order après 362 secondes, comme décrit dans le README.

### Paramètres de déploiement

| Paramètre | Valeur ou usage |
|---|---|
| KEYCLOAK_ISSUER | http://localhost:8180/realms/secure-shop |
| KEYCLOAK_JWK_SET_URI | Endpoint certs du realm via keycloak:8080 |
| KEYCLOAK_TOKEN_URI | Endpoint token interne, utilisé par Order |
| ORDER_SERVICE_CLIENT_SECRET | Même secret local pour l’import Keycloak et le client Order |
| DB_PASSWORD | Valeur propre à chaque base et à son application |
| security.jwt.audience | Identifiant du service qui reçoit la requête |

### Menaces et mesures

| Menace | Mesure dans le projet |
|---|---|
| Appel anonyme à un service | Jeton exigé, refus par défaut → 401 |
| Jeton falsifié ou modifié | Signature vérifiée avec la clé publique de Keycloak → 401 |
| Jeton volé ou périmé | Durée de vie de 5 minutes ; `exp` contrôlé |
| Jeton destiné à un service rejoué sur un autre | Contrôle de l'audience → 401 |
| Service interne compromis ou non autorisé | Authentifié mais **sans rôle** → 403 (`rogue-service`) ; un secret par client |
| Un client lit la commande d'un autre | Contrôle du propriétaire (ABAC) → 404 |
| Jeton trop puissant | `fullScopeAllowed=false` pour les clients de service ; rôles limités à ceux nécessaires |
| Accès direct aux bases | Aucun port de base publié ; réseau Docker privé |
| Secrets dans le dépôt | `.env` ignoré par Git ; seul `.env.example` (valeurs vides) est livré |

Les trois services journalisent les refus 401 et 403. Chaque événement contient le motif, la méthode, la route et le sujet du JWT validé pour un 403. Pour un 401, le sujet reste inconnu. L’en-tête de réponse `X-Request-ID` permet de retrouver la ligne correspondante. Le jeton et les paramètres de requête sont exclus.

### Limites de la démonstration

Un secret client volé permet d’usurper Order jusqu’à sa rotation. Avec `private_key_jwt`, Order signerait une assertion avec sa clé privée et Keycloak la vérifierait avec la clé publique enregistrée. La clé privée devrait être protégée et renouvelée. Les API vérifient les JWT localement et ne consultent aucun état de révocation. Keycloak fonctionne en mode de développement.

L’écoute locale restreint l’exposition sur le poste. Le réseau Compose transporte toutefois les requêtes en HTTP et les jetons Bearer sont rejouables pendant leur validité. En production, prévoir HTTPS, une politique de rotation, une gestion dédiée des secrets, un durcissement de Keycloak et, selon le modèle de menace, mTLS et TLS pour les bases. Le compte technique Keycloak doit être distinct des utilisateurs métier.

Les appels métier ne forment pas une transaction distribuée. Une panne après la réservation peut laisser du stock immobilisé. Une nouvelle tentative de paiement sans clé d’idempotence peut créer un doublon. Les entités JPA sont exposées directement et le schéma utilise la mise à jour Hibernate. Une exploitation durable nécessite notamment réconciliation, idempotence, DTO de réponse et migrations versionnées.

---

## Vérification du realm

Résultats consignés dans le dossier de soutenance lors de la vérification sur Keycloak **26.8.2** avec le fichier `keycloak/realm-export.json` livré, secrets fournis via le fichier local `.env`.

| Contrôle | Résultat observé |
|---|---|
| Import du realm avec variables d'environnement (`${…}`) | Realm `secure-shop` importé au démarrage |
| Claims de 5 jetons (destinations : Alice→Order, Bob→Inventory, Order→Inventory, Order→Payment, rogue→Inventory) | 5 contrôles réussis le 22 novembre 2026 |
| Alice (`customer`) demande `inventory-access` | `aud=inventory-service`, rôle `customer` seulement, aucun rôle `stock-*` → une réservation sera refusée (403) |
| Demande de jeton **sans** paramètre `scope` | Jeton **sans** `aud` → refusé (401) par tout service |
| `rogue-service` demande `payment-access` | `aud=payment-service`, **aucun** rôle → appel refusé (403) |
| Jeton demandé via le nom interne `keycloak:8080` (cas d'un conteneur) | Même `iss` que depuis l'hôte (`http://localhost:8180/…`) |
| Point d'accès JWKS via `keycloak:8080` | Répond ; clé de signature RS256 présente |
| Secret client erroné | 401 |
| Mot de passe erroné | 400 |
| `order-service` demande `order-access` | Refusé (`invalid_scope`) : un client n'obtient que les scopes prévus |
| Client public `postman-client` en Client Credentials | 401 : pas de compte de service |

## Résultats de recette

Les 21 tests JUnit des trois modules ont réussi sans base ni Keycloak. Ils exercent le filtre HTTP, les rôles, l’audience, les claims absents et les commandes sans propriétaire. Les tests HTTP ci-dessous utilisent des jetons signés par la véritable instance Keycloak. Newman a exécuté 39 requêtes et validé ses 44 assertions, préparation et compensation comprises. T25 a été exécuté séparément.

La colonne « Obtenu » reprend les réponses de la recette du 22 novembre 2026 sur la pile Docker locale.

| ID | Requête | Jeton | Attendu | Obtenu |
|---|---|---|---|---|
| T01 | `POST /api/orders` (commande confirmée) | Alice → Order | 201, `CONFIRMED` | 201 · CONFIRMED |
| T02 | `POST /api/orders` | aucun | 401 | 401 |
| T03 | `POST /api/orders` | jeton illisible | 401 | 401 |
| T04 | `POST /api/orders` | signature invalide | 401 | 401 |
| T05 | `POST /api/products/{id}/reserve` | jeton destiné à Payment | 401 (audience) | 401 |
| T06 | `POST /api/orders` | jeton destiné à Inventory | 401 (audience) | 401 |
| T07 | `GET /api/orders` | Alice (`customer`) | 403 | 403 |
| T08 | `GET /api/orders` | Bob (`admin`) | 200 | 200 |
| T09 | `GET /api/orders/{id}` | Alice (propriétaire) | 200 | 200 |
| T10 | `GET /api/orders/{id}` | Carol (autre client) | 404 (ABAC) | 404 |
| T11 | `GET /api/orders/{id}` | Bob (`admin`) | 200 | 200 |
| T12 | `POST …/reserve` | `rogue-service` | 403 | 403 |
| T13 | `POST /api/payments` | `rogue-service` | 403 | 403 |
| T14 | `POST /api/payments` | compte de service d'Order | 201 | 201 |
| T15 | `POST …/reserve` | compte de service d'Order | 200 | 200 |
| T16 | `POST /api/products` | Alice (`customer`) | 403 | 403 |
| T17 | `POST /api/products` | Bob (`admin`) | 201 | 201 |
| T18 | `GET /api/products` | Alice | 200 | 200 |
| T19 | `POST …/reserve` | Alice | 403 | 403 |
| T20 | `GET /api/payments/order/{id}` | compte de service d'Order | 403 (pas de `payment-read`) | 403 |
| T21 | `GET /api/payments/order/{id}` | Bob (`admin`) | 200 | 200 |
| T22 | `POST /api/orders` (rupture de stock) | Alice | 201, `OUT_OF_STOCK` | 201 · OUT_OF_STOCK |
| T23 | `POST /api/orders` (montant > 5000) | Alice | 201, `PAYMENT_FAILED`, stock restitué | 201 · PAYMENT_FAILED, stock restitué |
| T24 | `GET /api/orders/-1` | Bob | 404 | 404 |
| — | Route inconnue | jeton valide | 403 (refus par défaut) | 403 |
| T25 | `POST /api/orders` | jeton expiré (après 362 secondes) | 401 | 401 |

**Interprétation.** T01 se termine par CONFIRMED. T22 se termine par OUT_OF_STOCK. T23 se termine par PAYMENT_FAILED et le stock après compensation retrouve sa valeur initiale. T10 établit l’isolation entre deux clients ayant le même rôle. Les cas T05 et T12 distinguent le mauvais destinataire (401) du manque de droits chez le bon destinataire (403).

**T25 · 401 observé.** Un jeton valide d’Alice est conservé pendant 362 secondes, puis présenté à Order. Ce délai couvre les 300 secondes de validité et la tolérance d’horloge de Spring. La requête reçoit 401.

**Vérifications complémentaires.** Un appel interne au serveur de jetons produit le même émetteur que l’appel depuis l’hôte. Après une commande confirmée, une seconde commande aboutit pendant une suspension momentanée du seul conteneur Keycloak de recette. Les deux appels aval ont donc utilisé leurs jetons et clés en cache. IntelliJ IDEA 2025.3.3 a synchronisé le projet Maven extrait et recensé les trois modules dans sa configuration de compilation.

**Conclusion.** Pour cette boutique, la preuve de l’identité d’Order et une audience distincte par destinataire limitent l’usage de chaque jeton aux opérations prévues. Les tests d’accès entre clients et de compensation relient ces garanties au comportement observable d’une commande.
