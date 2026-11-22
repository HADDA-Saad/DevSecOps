# Secure Shop — Report additions and oral-defense kit

**What this file contains**

| Part | Content | Language | Where it goes |
|---|---|---|---|
| **A** | Sections integrated into [the French report](docs/RAPPORT.md): architecture, Keycloak concepts, token anatomy, verification results, test table, threats | French | Technical report |
| **B** | Questions the teacher may ask, with short answers | English (questions in French) | Study sheet |
| **C** | A 10-minute demo script | English | Presentation |

> The realm observations in A5 come from the project’s Keycloak 26.8.2 checks. A6 records the local Docker acceptance run of 22 November 2026.

---

# PART A — Compléments du rapport (français)

## A1. Architecture d'ensemble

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

## A2. Notions Keycloak utilisées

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

## A3. Anatomie d'un jeton

Deux jetons réels de la pile (valeurs d'identifiants volontairement omises) :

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

## A4. Décisions de chaque service, dans l'ordre

1. Signature valide (clé publique de Keycloak) ? Sinon **401**.
2. Jeton non expiré ? Sinon **401**.
3. Émetteur = notre realm ? Sinon **401**.
4. Audience = ce service ? Sinon **401**.
5. Le rôle exigé par la route est-il présent ? Sinon **403**.
6. Pour `GET /api/orders/{id}` : le `sub` du jeton est-il le propriétaire (ou le rôle `admin`) ? Sinon **404**, comme pour une commande absente.

Règle générale : **401** = identité non établie pour ce service ; **403** = identité établie, droit insuffisant. Toute route sans règle explicite est refusée.

## A5. Vérification du realm (résultats observés)

Réalisée sur Keycloak **26.8.2** avec le fichier `keycloak/realm-export.json` livré, secrets fournis via le fichier local `.env`.

| Contrôle | Résultat observé |
|---|---|
| Import du realm avec variables d'environnement (`${…}`) | Realm `secure-shop` importé au démarrage |
| Claims de 5 jetons (destinations : Alice→Order, Bob→Inventory, Order→Inventory, Order→Payment, rogue→Inventory) | 5 contrôles réussis |
| Alice (`customer`) demande `inventory-access` | `aud=inventory-service`, rôle `customer` seulement, aucun rôle `stock-*` → une réservation sera refusée (403) |
| Demande de jeton **sans** paramètre `scope` | Jeton **sans** `aud` → refusé (401) par tout service |
| `rogue-service` demande `payment-access` | `aud=payment-service`, **aucun** rôle → appel refusé (403) |
| Jeton demandé via le nom interne `keycloak:8080` (cas d'un conteneur) | Même `iss` que depuis l'hôte (`http://localhost:8180/…`) |
| Point d'accès JWKS via `keycloak:8080` | Répond ; clé de signature RS256 présente |
| Secret client erroné | 401 |
| Mot de passe erroné | 400 |
| `order-service` demande `order-access` | Refusé (`invalid_scope`) : un client n'obtient que les scopes prévus |
| Client public `postman-client` en Client Credentials | 401 : pas de compte de service |

## A6. Résultats de recette

Résultats observés le 22 novembre 2026. T25 utilise le script d’expiration séparé.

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

## A7. Menaces et mesures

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

**Risques résiduels** (à ajouter aux limites) : un secret client volé permet d'usurper Order (pas de mTLS ni d'authentification de client par clé privée) ; un JWT ne peut pas être révoqué avant son expiration ; le flux mot de passe de Postman est réservé aux tests ; Keycloak tourne en mode développement (`start-dev`, HTTP).

---

# PART B — Questions the teacher may ask (study sheet)

Questions are in French (as asked); answers are short and in English. Say them in your own words in French.

**Concepts**

1. **« Quelle est la différence entre authentification et autorisation ? »**
   Authentication proves *who* the caller is (Keycloak, the token). Authorization decides *what* that caller may do (roles + our rules in each service).

2. **« OAuth 2.0, OIDC et JWT : quel est le rôle de chacun ? »**
   OAuth 2.0 is the framework for obtaining and using tokens. OIDC adds the identity layer (standard claims, key discovery). JWT is the *format* of the access token: signed, self-contained.

3. **« Pourquoi 401 et pas 403 quand l'audience est mauvaise ? »**
   The token is not valid *for this service*, so the caller is not authenticated for it → 401. 403 is only for an authenticated caller who lacks the role.

4. **« Rôle de realm ou rôle de client ? »**
   Realm roles describe people and are global (`customer`, `admin`). Client roles belong to one service and describe what that service allows (`stock-write`). We use realm roles for users and client roles for services.

5. **« Qu'est-ce qu'un compte de service ? »**
   The technical user Keycloak creates for a confidential client. It holds the roles; the client authenticates as it using Client Credentials.

**Design choices**

6. **« Pourquoi Keycloak et pas votre propre serveur d'authentification ? »**
   Writing our own token server is long and a classic source of security bugs. Keycloak is open source, standard, and is what companies deploy; our Java code focuses on *verifying* tokens and enforcing rules in each microservice. (Alternatives: Auth0/Okta are SaaS; Spring Authorization Server is more work.)

7. **« Pourquoi des jetons séparés pour Inventory et Payment ? »**
   Each token has a single audience. A token stolen from Inventory is useless on Payment. It is least privilege applied to tokens.

8. **« Pourquoi Order utilise sa propre identité au lieu de transmettre le jeton de l'utilisateur ? »**
   It is real service-to-service authentication and keeps downstream permissions small and explicit. Drawback: Inventory and Payment do not see the end user (traceability), which we admit as a limit.

9. **« Pourquoi RBAC, et pourquoi ajouter de l'ABAC ? »**
   RBAC is simple, auditable, and native to Keycloak and Spring. But Alice and Carol have the same role, so RBAC cannot say "only *your* orders". The owner check (`sub` = `ownerId`) is the ABAC part.

10. **« Pourquoi pas PBAC ou ReBAC ? »**
    PBAC needs a policy engine (OPA, Cedar) and ReBAC a relationship store (OpenFGA, SpiceDB): extra components for three services and two kinds of users. We compare them in the report.

11. **« Pourquoi pas mTLS ? »**
    mTLS authenticates the service and encrypts the channel but carries no roles and needs a certificate lifecycle (PKI, rotation). We chose JWT for roles and audience. In production you would add mTLS (often via a service mesh) *on top*, not instead.

**How it works**

12. **« Comment un service vérifie-t-il la signature ? »**
    Keycloak signs with its private key (RS256). The service downloads the public keys from the JWKS address, picks the one named in the token's `kid`, and verifies. Keys are cached; the service does not call Keycloak per request.

13. **« Pourquoi `issuer` et l'adresse des clés sont-ils différents ? »**
    Tokens carry the public URL (`localhost:8180`) as issuer, but containers reach Keycloak at `keycloak:8080`. So each service fetches keys from the internal URL and checks `iss` against the fixed public URL. Keycloak is configured with `KC_HOSTNAME` and backchannel-dynamic so `iss` stays the same.

14. **« Order appelle-t-il Keycloak à chaque commande ? »**
    No. Spring caches the service token in memory and fetches a new one shortly before it expires.

15. **« Pourquoi désactiver le CSRF ? »**
    The API is stateless: no session, no cookie. The browser never attaches the token automatically, so the CSRF attack does not apply.

16. **« Pourquoi « refus par défaut » ? »**
    A route nobody wrote a rule for stays closed. Forgetting a rule becomes a closed door, not an open one.

17. **« Où est écrit le code du filtre JWT ? »**
    We did not write one. Spring Security's resource-server support provides the Bearer filter; we configured the decoder, the validators, the role conversion and the access rules.

**Robustness and limits**

18. **« Que se passe-t-il si Keycloak tombe ? »**
    Services keep validating tokens while their cached public keys last; for long outages validation of new keys fails, new logins fail, and Order cannot renew its service token (the order flow returns 502 once its cached token expires).

19. **« Peut-on révoquer un jeton ? »**
    Not before it expires (JWT is verified offline). That is why tokens last 5 minutes. If instant revocation were needed, you would use opaque tokens with introspection, at the cost of a network call per request.

20. **« Que se passe-t-il si le secret d'Order est volé ? »**
    The thief can impersonate Order. Mitigations: rotate the secret, restrict its network exposure; improvements: certificate-bound tokens or mTLS, or private_key_jwt, where Order signs a client assertion and Keycloak checks its registered public key.

21. **« Pourquoi le flux mot de passe ? »**
    Only for Postman tests: it lets us log in as Alice, Bob and Carol without a front end. It is discouraged by current security guidance; a real app would use Authorization Code with PKCE.

22. **« Pourquoi aucun port de base de données n'est publié ? »**
    Token checks protect the APIs, not the databases. If a DB port were open, anyone could bypass the APIs, so the databases live only on the private Docker network.

23. **« Quelles faiblesses assumez-vous ? »**
    HTTP and Keycloak dev mode (production needs HTTPS and a hardened Keycloak); password grant for tests; no distributed transaction or idempotent payments (a payment retry can double-charge); entities returned directly; `ddl-auto=update` instead of migrations; no mTLS.

---

# PART C — 10-minute demo script

Before the presentation, use the existing local `.env` (on a fresh installation, copy `.env.example` and fill each blank). Run `docker compose up -d --build`, wait for Keycloak and the three APIs to start, and keep Postman open with the imported collection and environment (fill the 5 secret variables from `.env`).

| Min | Show | Say |
|---|---|---|
| 0–1 | Architecture diagram (A1) | Three services, one identity provider, every service verifies every token (Zero Trust). |
| 1–2 | `docker-compose.yml` | No database port published; secrets come from `.env`; Keycloak has its own PostgreSQL. |
| 2–4 | Keycloak console → realm `secure-shop`: clients, roles, users, client scopes | Realm vs client roles; the `rogue-service` client has no role; audience scopes. |
| 4–5 | Run the "Jeton alice_order" request, decode the token | Point at `iss`, `aud`, `realm_access`, `exp` (300 s). |
| 5–6 | **T01**: Alice orders → 201 `CONFIRMED` | The whole chain worked: Alice → Order → service token → Inventory → service token → Payment. |
| 6–7 | **T02/T03**: no token, garbage token → 401 | Authentication failed. |
| 7–8 | **T05**: Payment-audience token on Inventory → 401 | Audience isolation. |
| 8–9 | **T07** (Alice lists all orders → 403), **T10** (Carol reads Alice's order → 404), **T12** (`rogue-service` → 403) | Compare role denial (403) with a hidden order (404). Match a 403 response’s X-Request-ID to the service log. |
| 9–10 | Open `SecurityConfig` (rules, `denyAll`) and `ServiceCredentials` (token cache) | The small amount of Java we wrote; the rest is Spring Security and Keycloak. Finish with the limits (A7). |

**If something breaks live:** first check that Keycloak finished starting (`docker compose logs --tail 20 keycloak`) and that the token request included `scope`.
