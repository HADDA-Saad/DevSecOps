# Plan du projet

**Date limite Moodle : 24/11/2026 avant minuit.**

Légende : ✅ terminé · ⏳ à faire

## Phase 1 — Microservices indépendants ✅

- ✅ Projet Maven multi-modules (POM agrégateur) importable dans IntelliJ
- ✅ Inventory Service : table `products`, consultation, création, vérification, réservation et libération du stock
- ✅ Payment Service : table `payments`, paiement simulé (accepté si montant ≤ 5000)
- ✅ Order Service : table `orders`, création et consultation des commandes
- ✅ Une base PostgreSQL par service

## Phase 2 — Communication interservices ✅

- ✅ OpenFeign dans Order Service (`InventoryClient`, `PaymentClient`)
- ✅ Workflow complet : stock → réservation → paiement → compensation si refus
- ✅ Gestion des erreurs distantes (404, 502)
- ✅ Dockerfile multi-stage par service (exécution en utilisateur non-root)
- ✅ Docker Compose complet : 3 services + 3 bases, résolution par nom (sans Eureka)

## Phase 3 — Keycloak ⏳

- ⏳ Ajouter Keycloak dans Docker Compose (port hôte 8180, 8080 étant pris par Order Service)
- ⏳ Créer le realm du projet
- ⏳ Créer les clients confidentiels (Client Credentials) : `order-service`, `client-app` (Postman),
  `unauthorized-client` (test 403)
- ⏳ Définir les rôles et les attribuer aux service accounts
- ⏳ Ajouter un audience mapper pour que chaque token cible un service précis
- ⏳ Régler la durée de vie des tokens (courte, pour tester l'expiration)
- ⏳ Exporter le realm (`realm-export.json`) et l'importer automatiquement au démarrage
- ⏳ Résoudre le problème d'issuer (`localhost` vs `keycloak`) entre l'hôte et les conteneurs
- ⏳ Secrets des clients dans `.env` (non versionné), avec un `.env.example`

## Phase 4 — Sécurisation des services ⏳

- ⏳ Spring Security + OAuth2 Resource Server dans les 3 services (validation des JWT : signature, expiration, issuer, audience)
- ⏳ Convertisseur des rôles Keycloak vers les autorités Spring
- ⏳ Protection des endpoints par rôle (RBAC)
- ⏳ Order Service : obtention de son propre token (OAuth2 Client) et ajout automatique dans les requêtes Feign
- ⏳ Réponses 401 / 403 claires

## Phase 5 — Tests et finalisation ⏳

- ⏳ Collection Postman :
  - token valide + bons droits → 200 / 201
  - pas de token → 401
  - token invalide ou expiré → 401
  - token valide, droits insuffisants → 403
- ⏳ Mise à jour du README (installation, configuration de Keycloak)
- ⏳ Rapport :
  - solutions existantes (mTLS, JWT, OAuth 2.0/OIDC, API keys)
  - modèles de contrôle d'accès (RBAC, ABAC, PBAC, ReBAC)
  - avantages et inconvénients de chaque choix, critères de décision
  - architecture du module et fonctionnement des composants
  - installation et configuration
  - limites (ex. idempotence des paiements, pas de mTLS)
- ⏳ Archive finale importable dans IntelliJ et dépôt sur Moodle
