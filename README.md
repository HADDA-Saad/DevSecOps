# Secure Shop

Une commande sollicite trois services Java. Order authentifie le client, Inventory réserve le stock et Payment simule le paiement. Chaque service vérifie la signature, l’émetteur, les dates de validité et l’audience du jeton reçu. Le sujet de la commande provient du jeton signé.

## Démarrage

Installer Docker avec Compose et prévoir les ports locaux 8080, 8082, 8083 et 8180. Le premier démarrage télécharge des images et des dépendances Maven. Depuis le dossier contenant le POM racine, conserver le fichier `.env` existant. Pour une première installation, copier `.env.example` vers `.env` et attribuer une valeur secrète distincte à chaque champ vide. Docker Compose lit ce fichier au démarrage.

```sh
docker compose config --quiet
docker compose up -d --build
docker compose logs --tail 20 keycloak
```

Les mots de passe PostgreSQL servent à initialiser les volumes au premier lancement. Pour les changer sur une base existante, faire également la rotation du mot de passe du rôle PostgreSQL.

Attendre que Keycloak annonce l’import du realm `secure-shop` au premier démarrage et que chaque application Spring affiche `Started`. La console se trouve à http://localhost:8180/admin/. L’administrateur technique utilise `KEYCLOAK_ADMIN` et `KEYCLOAK_ADMIN_PASSWORD` du fichier local. Pour arrêter la stack en conservant les conteneurs et leurs données, utiliser `docker compose stop`, puis `docker compose start` pour la reprendre.

## Architecture

```text
Alice / Bob ── jeton destiné à Order ──► Order :8080 ──► PostgreSQL Order
                                           │
                    jeton Inventory ───────┼──► Inventory :8082 ──► PostgreSQL Inventory
                    jeton Payment ─────────└──► Payment   :8083 ──► PostgreSQL Payment

Keycloak :8180 ──► PostgreSQL Keycloak
   Émet les jetons ; fournit les clés publiques aux trois services.
```

Order obtient deux jetons via OAuth 2.0 Client Credentials. Chaque intercepteur Feign utilise l’enregistrement de son destinataire. Les services joignent Keycloak à `http://keycloak:8080` depuis Docker et valident l’émetteur public `http://localhost:8180/realms/secure-shop`. Les quatre bases PostgreSQL restent sur le réseau Docker.

## Comptes et autorisations

| Identité | Accès |
|---|---|
| Alice et Carol (`customer`) | Créer une commande, consulter leurs propres commandes par ID et lire le catalogue |
| Bob (`admin`) | Créer et consulter les commandes, administrer les produits, lire les disponibilités et les paiements |
| `order-service` | Lire les disponibilités, réserver ou libérer du stock, créer un paiement |
| `rogue-service` | Obtenir un jeton destiné à Inventory ou Payment sans droit métier |

| Requête | Rôles admis |
|---|---|
| POST /api/orders | customer, admin |
| GET /api/orders | admin |
| GET /api/orders/{id} | admin, ou customer propriétaire |
| GET /api/products et /api/products/{id} | customer, admin, stock-read |
| GET /api/products/{id}/availability?quantity=1 | stock-read, admin |
| POST /api/products/{id}/reserve ou /release | stock-write |
| POST /api/products | admin |
| POST /api/payments | payment-create |
| GET /api/payments/{id} et /api/payments/order/{orderId} | payment-read, admin |

Un appel sans jeton valide reçoit 401 avec un challenge Bearer. Un appel authentifié avec des droits insuffisants reçoit 403. Pour chaque refus 401 ou 403, le service inscrit le statut, le motif, la méthode, la route et le sujet authentifié lorsqu’il est connu dans son journal. L’en-tête `X-Request-ID` permet de retrouver cet événement. Une ancienne commande sans propriétaire est accessible à un administrateur.

## Essai dans Postman

Importer les deux fichiers de `postman/`, sélectionner l’environnement local et remplir ses cinq variables secrètes avec les valeurs de `.env`. Lancer la collection entière avec le Collection Runner. Elle obtient les jetons en mémoire, crée deux produits de test, exécute T01 à T24 et compare le stock avant et après un paiement refusé. Chaque exécution ajoute des données de démonstration.

Pour vérifier T25 séparément dans Postman, demander un jeton Alice destiné à Order et copier la valeur `access_token` de la réponse. Dans une nouvelle requête `POST http://localhost:8080/api/orders`, choisir **Authorization → Bearer Token** et coller cette valeur. Attendre 362 secondes après son émission, puis envoyer la requête avec le même jeton. Order doit répondre **401**.

## Vérification et import IntelliJ

Ouvrir le `pom.xml` racine comme projet Maven dans IntelliJ IDEA, sélectionner un JDK 17 ou compatible, puis synchroniser Maven. Le projet regroupe `order-service`, `inventory-service` et `payment-service`. L’exécution complète se fait avec Docker Compose. Pour les tests Java locaux, prévoir également Maven 3.9.

```sh
mvn -q test
```

Les tests Java fonctionnent sans serveur d’identité ni base. La recette HTTP dans Postman utilise les services démarrés avec Docker Compose.

## Diagnostic

- **401** — vérifier l’URL du realm, le paramètre `scope` (order-access, inventory-access ou payment-access) et l’expiration du jeton.
- **403** — vérifier le rôle exigé par la route. Une commande absente ou appartenant à un autre client donne la même réponse 404.
- **502 sur Order** — vérifier les journaux d’Order et la disponibilité de Keycloak, Inventory et Payment.
- **Realm existant** — Keycloak ignore le fichier d’import si le realm existe déjà. Pour une recette vierge, utiliser un projet Compose jetable avec des ports libres. La commande `docker compose down -v` supprime tous les volumes de ce projet.
- **Usage local** — la démonstration utilise HTTP et le flux mot de passe pour les comptes de test. Le rapport décrit les changements nécessaires avant une exposition publique.

Le rapport technique et les résultats de recette figurent dans [docs/RAPPORT.md](docs/RAPPORT.md).

Le [guide de compréhension du projet](docs/COMPRENDRE_SECURE_SHOP.pdf) suit une commande et explique les jetons, les refus d’accès et la démonstration.
