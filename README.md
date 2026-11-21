# Authentification et autorisation interservices (Zero Trust)

Projet du cours **Ingénierie des Systèmes Sécurisés** (A.U. 2026/2027).

Application de 3 microservices Spring Boot qui collaborent pour traiter une commande. Chaque service devra
prouver son identité et ses droits avant d'appeler un autre service : OAuth 2.0 Client Credentials, JWT
délivrés par Keycloak et RBAC (à venir, voir [PLAN.md](PLAN.md)).

## Architecture

```
            Client (Postman / curl)
                     │
                     ▼
            ┌─────────────────┐
            │  Order Service  │ :8080 ──► order-db (PostgreSQL)
            └────────┬────────┘
          OpenFeign  │  OpenFeign
          ┌──────────┴──────────┐
          ▼                     ▼
┌───────────────────┐  ┌──────────────────┐
│ Inventory Service │  │ Payment Service  │
│      :8082        │  │      :8083       │
└─────────┬─────────┘  └────────┬─────────┘
          ▼                     ▼
    inventory-db            payment-db
```

- **Une base par service** : aucun service n'accède à la base d'un autre. Toute communication passe par les API REST.
- **Pas d'Eureka** : les services se trouvent par leur nom grâce au DNS interne de Docker Compose
  (ex. `http://inventory-service:8082`).

### Workflow d'une commande

1. Le client envoie `POST /api/orders` à Order Service.
2. Order Service vérifie le stock auprès d'Inventory Service et récupère le prix.
3. Order Service réserve le stock.
4. Order Service demande le paiement à Payment Service.
5. Si le paiement est refusé, le stock est remis (compensation).

| Statut final | Signification |
|---|---|
| `CONFIRMED` | stock réservé et paiement accepté |
| `OUT_OF_STOCK` | stock insuffisant |
| `PAYMENT_FAILED` | paiement refusé (montant > 5000), stock remis |

## Technologies

Java 17, Spring Boot 4.2, Spring Data JPA, PostgreSQL 16, Spring Cloud OpenFeign, Docker Compose, Maven.

## Prérequis

- Docker et Docker Compose
- Pour le développement : Java 17 et IntelliJ IDEA

## Lancement

### Tout le système avec Docker

```bash
docker compose up -d --build
```

Le premier build prend quelques minutes (téléchargement des dépendances Maven). Les suivants sont rapides.

Après une modification d'un service, ne reconstruire que celui-ci :

```bash
docker compose up -d --build order-service
```

Arrêter : `docker compose down`

### Développement depuis IntelliJ

1. *File → Open* sur le `pom.xml` racine (les 3 modules sont importés).
2. Lancer uniquement les bases : `docker compose up -d inventory-db payment-db order-db`
3. Démarrer `InventoryServiceApplication`, `PaymentServiceApplication`, puis `OrderServiceApplication`.

## Ports

| Composant | Port |
|---|---|
| order-service | 8080 |
| inventory-service | 8082 |
| payment-service | 8083 |
| inventory-db / payment-db / order-db | 5433 / 5434 / 5435 |

## API

### Order Service (`:8080`)

| Méthode | Endpoint | Description |
|---|---|---|
| POST | `/api/orders` | Passer une commande `{"productId": 1, "quantity": 2}` |
| GET | `/api/orders` | Lister les commandes |
| GET | `/api/orders/{id}` | Consulter une commande |

### Inventory Service (`:8082`)

| Méthode | Endpoint | Description |
|---|---|---|
| GET | `/api/products` | Lister les produits |
| GET | `/api/products/{id}` | Consulter un produit |
| POST | `/api/products` | Créer un produit `{"name": "...", "price": 10, "quantity": 5}` |
| GET | `/api/products/{id}/availability?quantity=N` | Vérifier le stock |
| POST | `/api/products/{id}/reserve` | Retirer du stock `{"quantity": N}` |
| POST | `/api/products/{id}/release` | Remettre en stock `{"quantity": N}` |

Produits créés au démarrage : Laptop (1200 €, stock 10), Smartphone (800 €, stock 25), Casque audio (150 €, stock 0).

### Payment Service (`:8083`)

| Méthode | Endpoint | Description |
|---|---|---|
| POST | `/api/payments` | Payer `{"orderId": 1, "amount": 2400}`. Accepté si montant ≤ 5000 |
| GET | `/api/payments/{id}` | Consulter un paiement |
| GET | `/api/payments/order/{orderId}` | Paiements d'une commande |

## Tests rapides

```bash
# Commande confirmée (2 x 1200 = 2400)
curl -X POST localhost:8080/api/orders -H 'Content-Type: application/json' -d '{"productId":1,"quantity":2}'

# Paiement refusé (5 x 1200 = 6000 > 5000)
curl -X POST localhost:8080/api/orders -H 'Content-Type: application/json' -d '{"productId":1,"quantity":5}'

# Rupture de stock
curl -X POST localhost:8080/api/orders -H 'Content-Type: application/json' -d '{"productId":3,"quantity":1}'
```

## Structure du projet

```
.
├── pom.xml                 # POM agrégateur (ouvre les 3 modules dans IntelliJ)
├── docker-compose.yml
├── PLAN.md                 # étapes du projet et avancement
├── order-service/          # commandes + clients Feign (client/)
├── inventory-service/      # produits et stock
└── payment-service/        # paiements simulés
```

Chaque service suit le même découpage : `controller/`, `service/`, `repository/`, `entity/`, `dto/`.
