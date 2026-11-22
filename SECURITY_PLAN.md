<div align="center">

# 🔐 SECURITY IMPLEMENTATION PLAN
### Inter-service Authentication & Authorization — Zero Trust on 3 Spring Boot microservices

**Keycloak 26.8.2 · OAuth 2.0 (Client Credentials) · OIDC · JWT · RBAC (+ ABAC demo) · Spring Security 7**

| | |
|---|---|
| **Course** | Ingénierie des Systèmes Sécurisés — A.U. 2026/2027 |
| **Deadline** | **24/11/2026 before midnight** (Moodle) — no late delivery accepted |
| **Executor** | Astra (AI agent) — implements this file from A to Z |
| **Plan date** | 2026-11-22 |
| **Language of deliverables** | Code comments, README and report in **French** (the existing project is French). This plan is in English. |

</div>

---

## 📑 Table of contents

0. [Rules for the executor](#0--rules-for-the-executor-astra-read-this-first)
1. [Goal and scope](#1--goal-and-scope)
2. [Starting point and faults to correct](#2--starting-point-and-faults-to-correct)
3. [Target architecture and technologies](#3--target-architecture-and-technologies)
4. [Security design (full description)](#4--security-design-full-description)
5. [Keycloak realm specification](#5--keycloak-realm-specification)
6. [Implementation phases (with gates)](#6--implementation-phases-with-gates)
7. [Configuration reference](#7--configuration-reference)
8. [Test plan](#8--test-plan)
9. [Deliverables: README, report, archive](#9--deliverables-readme-report-archive)
10. [Known pitfalls](#10--known-pitfalls-read-before-coding)
11. [What was verified and what was not](#11--what-was-verified-and-what-was-not)
12. [Final checklist](#12--final-checklist)

---

## 0 · Rules for the executor (Astra, read this first)

> [!IMPORTANT]
> This file **replaces the old `PLAN.md`** in the repository. If the two disagree, this file wins. At the end, rewrite `PLAN.md` so it reflects the real final state (all phases done).

1. **Work phase by phase, in order.** Every phase ends with a **GATE** (acceptance checks). Do **not** start the next phase until the gate passes. If a gate fails, find the cause and fix it. Do not skip it.
2. **Never weaken security to make a test pass.** No `permitAll()` on business endpoints, no disabling signature/issuer/audience validation, no "temporary" bypass.
3. **Do not change business logic.** The order workflow (check stock → reserve → pay → compensate), DTOs, entities (except the one field in §4.8), seed data and package structure stay as they are.
4. **Keep services independent.** No shared Maven module, no shared Java code between services. Each service owns its security config (the 3 configs are similar but separate). This matches the existing design ("aucun code partagé").
5. **Do not change Spring Boot (4.2.0), Spring Cloud (2026.0.0) or Java (17) versions** in the poms. Only add the dependencies listed here.
6. **Never print, log or commit secrets or tokens.** `.env` stays out of git (already in `.gitignore`); ship `.env.example`.
7. **Language:** code comments, README, report → French. Identifiers, config keys, commit-style messages → English or as the existing code does.
8. **Report honestly.** At the end, produce a short summary: what you did, every gate result, anything you could not verify (and why).
9. **Cleanliness:** the final archive must not contain `target/`, `.idea/`, `*.iml`, `.env`, logs, or any real secret.
10. If something in this plan is **impossible or contradicts what you observe**, stop and report it with evidence, instead of guessing. The Keycloak sections (§5) and Spring details were written without being able to compile or run everything (see §11), so observations from the real system win over this text — but you must say so explicitly.

---

## 1 · Goal and scope

**The brief (summary):** implement an authentication/authorization solution between microservices ("Zero Trust: never trust, always verify"), integrate it in an application of 3 collaborating microservices, justify the chosen mechanisms by comparing them with the alternatives, and deliver a report plus a Java project importable in IntelliJ.

### ✅ We implement

| Area | Choice |
|---|---|
| Identity provider | **Keycloak** (configured, not coded) |
| Authentication | **OAuth 2.0** — *Client Credentials* (service → service), *Password grant* (tests only, user → Keycloak) |
| Identity/discovery layer | **OIDC** (standard claims, JWKS public keys) |
| Token format | **JWT** access tokens, signed by Keycloak, verified locally by each service |
| Authorization | **RBAC** (realm roles for people, client roles for services) |
| Fine-grained demo | **ABAC** — "a customer only reads *their own* orders" |
| Hardening | secrets in `.env`, no published DB ports, dedicated Keycloak DB, deny-by-default, short token lifetime, per-service audience |

### 📖 We only *discuss* (in the report, with pros/cons)

mTLS, API keys, PBAC, ReBAC, opaque tokens + introspection, service mesh (Istio/SPIFFE), token exchange.

### ❌ Out of scope

User-facing UI (login/register pages: Keycloak already provides them), API gateway, mTLS implementation, fixing the business-level weaknesses listed in §2.2 (they go in the report's "limits" section).

---

## 2 · Starting point and faults to correct

### 2.1 What already exists (read from the repository)

```
secure-microservices/                 (root pom aggregator, 3 modules)
├── docker-compose.yml                3 services + 3 PostgreSQL 16 (one DB per service)
├── order-service/      :8080         Spring Boot 4.2.0, Java 17, Feign clients, JPA, validation, Lombok
├── inventory-service/  :8082         products + stock (reserve / release / availability)
├── payment-service/    :8083         simulated payments (refused if amount > 5000)
├── README.md, PLAN.md (outdated), .gitignore (already ignores .env)
```

Packages: `com.issec.order|inventory|payment` with `controller/ service/ repository/ entity/ dto/` (+ `client/` in order, `config/` in inventory). Services find each other by Docker DNS names (`http://inventory-service:8082`, `http://payment-service:8083`). **Currently nothing is secured**: no Spring Security, no Keycloak, every endpoint is open.

### 2.2 Faults / weaknesses

| # | Fault | Action |
|---|---|---|
| F1 | **No authentication/authorization at all** | **Fix** — this is the whole project (§4–§6) |
| F2 | **DB passwords hardcoded** in `docker-compose.yml` (`inventory/inventory`, …) | **Fix** — move to `.env` (§7) |
| F3 | **DB ports published to the host** (5433/5434/5435) → anyone on the network could bypass the API | **Fix** — remove the `ports:` of all databases. DBs are reachable only on the private Docker network. |
| F4 | No database for Keycloak (its default embedded H2 is lost on container removal) | **Fix** — add `keycloak-db` (PostgreSQL 16) |
| F5 | `Order` has no owner → impossible to say "your own orders" | **Fix** — add `ownerId` (§4.8) |
| F6 | Order workflow is not transactional; a failed `release` after a refused payment leaves inconsistent stock | **Do not fix.** Mention in the report ("limites") |
| F7 | Payments are not idempotent (a retried request charges twice) | **Do not fix.** Report |
| F8 | Controllers return JPA entities directly (no response DTOs) | **Do not fix.** Report |
| F9 | `ddl-auto=update` instead of migrations (Flyway/Liquibase) | **Do not fix.** Report |
| F10 | Service ports 8080/8082/8083 are published | **Keep** (needed to demonstrate 401/403 directly on each service). Report: "in production only a gateway/Order would be exposed". |
| F11 | Old `PLAN.md` outdated | **Rewrite** at the end |

> [!NOTE]
> Consequence of F3: services can no longer be started from IntelliJ against `localhost:543x` databases. **The system runs with Docker Compose.** IntelliJ is used to open, browse and compile the project. State this clearly in the README.

---

## 3 · Target architecture and technologies

### 3.1 Overview

```mermaid
flowchart LR
    subgraph HOST["Your machine"]
        PM["Postman / curl<br/>(client)"]
    end

    subgraph DOCKER["Docker network (private)"]
        KC["🔑 Keycloak 26.8.2<br/>realm: secure-shop<br/>host port 8180 → container 8080"]
        KCDB[("keycloak-db<br/>PostgreSQL 16")]
        O["📦 Order Service :8080<br/>resource server + OAuth2 client"]
        I["🏬 Inventory Service :8082<br/>resource server"]
        P["💳 Payment Service :8083<br/>resource server"]
        ODB[("order-db")]
        IDB[("inventory-db")]
        PDB[("payment-db")]
    end

    PM -- "① login: token request" --> KC
    PM -- "② Bearer JWT (aud=order-service)" --> O
    O -- "③ client_credentials token request" --> KC
    O -- "④ Bearer JWT (aud=inventory-service)" --> I
    O -- "④ Bearer JWT (aud=payment-service)" --> P
    I -. "fetch public keys (JWKS), cached" .-> KC
    P -. "fetch public keys (JWKS), cached" .-> KC
    O -. "fetch public keys (JWKS), cached" .-> KC
    KC --- KCDB
    O --- ODB
    I --- IDB
    P --- PDB
```

### 3.2 Technologies — what each is for, and whether we code it

| Technology | Role in this project | We code it? |
|---|---|---|
| **Keycloak 26.8.2** (`quay.io/keycloak/keycloak:26.8.2`) | Authorization server: stores users/clients/roles, issues signed JWTs, publishes public keys | **No** — configured through an imported realm JSON |
| **PostgreSQL 16** (`keycloak-db`) | Keycloak's own database | No |
| **OAuth 2.0 Client Credentials** | How Order Service proves *its own* identity (client id + secret) to get a token | Configured in Spring |
| **OAuth 2.0 Password grant** | Test-only way for Postman to log in alice/bob/carol | Configuration only (Keycloak client) |
| **OIDC** | Standard claims + discovery; Keycloak exposes the JWKS endpoint services use | Used implicitly |
| **JWT** | Signed, self-contained access token carrying identity, audience, roles, expiry | Not coded (Keycloak issues, Spring verifies) |
| **Spring Security OAuth2 Resource Server** | In each service: built-in bearer-token filter + JWT decoder | **Yes** — config + small classes |
| **Spring Security OAuth2 Client** | In Order only: fetches and caches service tokens | **Yes** — config |
| **OpenFeign** (already used) | HTTP calls Order → Inventory/Payment; we add a `RequestInterceptor` that attaches the token | **Yes** — small interceptor |
| **Docker Compose** | Runs everything | Updated |
| **Postman + JUnit (`spring-security-test`)** | Prove 200/401/403 cases | **Yes** |

> [!TIP]
> No custom JWT filter is written. Spring's built-in `BearerTokenAuthenticationFilter` (enabled by `oauth2ResourceServer(jwt…)`) does the parsing and signature check. We only add: a role converter, an audience validator, access rules, and 401/403 JSON handlers.

### 3.3 Names, ports, identifiers (use exactly these)

| Item | Value |
|---|---|
| Realm | `secure-shop` |
| Keycloak host URL (public/issuer) | `http://localhost:8180` |
| Keycloak URL inside Docker | `http://keycloak:8080` |
| Issuer (`iss` claim) | `http://localhost:8180/realms/secure-shop` |
| JWKS (internal) | `http://keycloak:8080/realms/secure-shop/protocol/openid-connect/certs` |
| Token endpoint (internal) | `http://keycloak:8080/realms/secure-shop/protocol/openid-connect/token` |
| Service ids / audiences | `order-service`, `inventory-service`, `payment-service` |
| Test client for users | `postman-client` |
| Negative-test service | `rogue-service` |
| Audience client scopes | `order-access`, `inventory-access`, `payment-access` |
| Users | `alice` (customer), `carol` (customer), `bob` (admin) |

---

## 4 · Security design (full description)

### 4.1 Principles (Zero Trust mapped to concrete mechanisms)

| Principle | How it is enforced here |
|---|---|
| **Never trust, always verify** | Every service verifies every token itself (signature, expiry, issuer, audience). No service trusts "internal" callers. |
| **Strong identity for every caller** | People authenticate to Keycloak; services authenticate with client id + secret (Client Credentials). |
| **Least privilege** | Each service account gets only the client roles it needs; tokens carry only what the client scope allows (`fullScopeAllowed=false`). |
| **Limit blast radius** | Short token life (5 min); **audience restriction** so a token meant for Inventory is useless on Payment. |
| **Deny by default** | `anyRequest().denyAll()` — an endpoint without an explicit rule is closed. |
| **Defense in depth** | DB unreachable from outside Docker; secrets outside the repo; non-root containers (already the case). |

### 4.2 Who calls whom (two kinds of identities)

| Identity | Examples | Authenticates via | Authorization comes from |
|---|---|---|---|
| **Human user** | alice, carol (customers), bob (admin) | Password grant on `postman-client` (test only) | **Realm roles** `customer`, `admin` (`realm_access.roles`) |
| **Service** | `order-service` (calls Inventory/Payment), `rogue-service` (negative test) | Client Credentials with client secret | **Client roles** on the *target* service (`resource_access.<target>.roles`) |

Order Service uses **its own identity** when calling Inventory/Payment (it does **not** forward the user's token). Trade-off for the report: simpler and a real service-to-service authentication, but the downstream services do not see the end user.

### 4.3 The three roles of OAuth 2.0 in this project

| OAuth role | Who | Our work |
|---|---|---|
| Authorization server | Keycloak | Configure only |
| Client | Postman (users) · **Order Service** (service) | Order: Spring OAuth2 Client + Feign interceptor |
| Resource server | **Order, Inventory, Payment** | Spring Security config in each |

### 4.4 End-to-end flow of one order

```mermaid
sequenceDiagram
    autonumber
    actor U as Alice (customer)
    participant K as Keycloak
    participant O as Order Service
    participant I as Inventory Service
    participant P as Payment Service

    U->>K: token request (password grant, scope order-access)
    K-->>U: JWT-A (aud order-service, realm role customer)
    U->>O: POST /api/orders with Bearer JWT-A
    Note over O: verify signature, exp, iss, aud, role customer
    O->>K: token request (client_credentials, scope inventory-access)
    K-->>O: JWT-B (aud inventory-service, roles stock-read and stock-write)
    O->>I: GET availability with Bearer JWT-B
    Note over I: verify signature, exp, iss, aud, role stock-read
    I-->>O: available, unit price
    O->>I: POST reserve with Bearer JWT-B
    Note over I: role stock-write required
    I-->>O: stock reserved
    O->>K: token request (client_credentials, scope payment-access)
    K-->>O: JWT-C (aud payment-service, role payment-create)
    O->>P: POST /api/payments with Bearer JWT-C
    Note over P: verify signature, exp, iss, aud, role payment-create
    P-->>O: SUCCESS
    O-->>U: 201 order CONFIRMED
```

Notes:
- Service tokens (JWT-B, JWT-C) are **cached by Spring** until shortly before expiry. Keycloak is **not** called per request.
- Services never call Keycloak per request either: they verify signatures with the **public keys (JWKS)** they download once and cache.

### 4.5 What each service checks on every request

```mermaid
flowchart TD
    A["Request arrives"] --> B{"Authorization: Bearer present?"}
    B -- no --> R1["401 Unauthorized"]
    B -- yes --> C{"Signature valid with Keycloak public key?"}
    C -- no --> R1
    C -- yes --> D{"Not expired?"}
    D -- no --> R1
    D -- yes --> E{"iss equals our realm URL?"}
    E -- no --> R1
    E -- yes --> F{"aud contains THIS service?"}
    F -- no --> R1
    F -- yes --> G["Build authorities from realm_access and own resource_access"]
    G --> H{"Role allowed for this endpoint?"}
    H -- no --> R2["403 Forbidden"]
    H -- yes --> I["Controller runs, ABAC owner check on orders"]
    I -- visible --> J["2xx response"]
    I -- hidden or absent --> R3["404 Not Found"]
```

**401 vs 403 (must be exact):** 401 = the caller is not authenticated *for this service* (missing/invalid/expired token, wrong signature, wrong issuer, **wrong audience**). 403 = authenticated and addressed to this service, but the role is insufficient.

### 4.6 Role model

```mermaid
flowchart LR
    subgraph REALM["Realm roles (people)"]
        customer
        admin
    end
    subgraph INV["Client roles on inventory-service"]
        sr["stock-read"]
        sw["stock-write"]
    end
    subgraph PAY["Client roles on payment-service"]
        pc["payment-create"]
        pr["payment-read"]
    end

    alice --> customer
    carol --> customer
    bob --> admin
    SA1["service account of order-service"] --> sr
    SA1 --> sw
    SA1 --> pc
    SA2["service account of rogue-service"] -. "no roles" .-> NONE(("∅"))
```

### 4.7 Permission matrix (RBAC) — the contract

Authorities are built as `ROLE_<name>`: realm roles → `ROLE_customer`, `ROLE_admin`; **only the client roles of the service itself** → `ROLE_stock-read`, … (a service ignores `resource_access` entries of other services). Role names are unique across realm and client roles, so no collision.

| Service | Endpoint | Allowed roles |
|---|---|---|
| **Order** (aud `order-service`) | `POST /api/orders` | `customer`, `admin` |
| | `GET /api/orders` | `admin` |
| | `GET /api/orders/{id}` | `customer` (**own orders only**, ABAC), `admin` (all) |
| **Inventory** (aud `inventory-service`) | `GET /api/products`, `GET /api/products/{id}` | `admin`, `customer`, `stock-read` |
| | `GET /api/products/{id}/availability` | `stock-read`, `admin` |
| | `POST /api/products/{id}/reserve`, `POST /api/products/{id}/release` | `stock-write` |
| | `POST /api/products` | `admin` |
| **Payment** (aud `payment-service`) | `POST /api/payments` | `payment-create` |
| | `GET /api/payments/{id}`, `GET /api/payments/order/{orderId}` | `payment-read`, `admin` |
| *any other path* | | **denied** (deny by default) |

### 4.8 ABAC demo (small, mandatory in this plan)

Rule: **a `customer` can read an order only if `order.ownerId == jwt.sub`; an `admin` can read any.**

- Add `private String ownerId;` (nullable) to `Order`. `ddl-auto=update` adds the column. Old rows keep `null`.
- On `POST /api/orders`, set `ownerId = jwt.getSubject()` (inject `@AuthenticationPrincipal Jwt jwt` in the controller and pass the subject to the service).
- On `GET /api/orders/{id}`: if the caller has `ROLE_admin` → return; otherwise if `ownerId` ≠ caller `sub` → respond **404** (`ResponseStatusException(HttpStatus.NOT_FOUND)`); orders with `ownerId == null` are readable by admin only.
- `GET /api/orders` stays admin-only.
- In the report: this is the textbook case where RBAC is not enough (alice and carol have the same role).

### 4.9 Threat model (use in the report)

| Threat | Mitigation |
|---|---|
| Anonymous call to any service | Bearer token required, deny by default → 401 |
| Forged or tampered token | Signature verified with Keycloak public key → 401 |
| Stolen/expired token | 5-minute lifetime; `exp` checked |
| Token meant for service A replayed on service B | **Audience** check → 401 |
| Compromised or rogue internal service | Authenticated but **no roles** → 403; secrets per client |
| Customer reads someone else's order | ABAC owner check → 404 |
| Privilege escalation via over-broad tokens | `fullScopeAllowed=false`, roles only for needed clients |
| Direct DB access | No published DB ports; secrets not in repo |
| Secrets leaked in Git | `.env` ignored, `.env.example` only |

**Residual risks (report "limites"):** no mTLS (a leaked client secret is enough to impersonate a service); password grant is deprecated in OAuth 2.1 and used only for tests; JWTs cannot be revoked before expiry (mitigated by short lifetime); Keycloak runs in `start-dev` (dev mode, HTTP); service ports published for the demo; F6–F9 above.

### 4.10 Alternatives to compare in the report

| Topic | Chosen | Compared with |
|---|---|---|
| Authentication | OAuth2/OIDC + JWT via Keycloak | mTLS, API keys, opaque tokens with introspection, custom auth server (Spring Authorization Server) |
| Access control | RBAC (+ ABAC demo) | ABAC, PBAC (OPA/Cedar), ReBAC (OpenFGA/SpiceDB) |
| IdP | Keycloak | Auth0/Okta (SaaS), Spring Authorization Server |

Key arguments to include: mTLS authenticates the *service* at transport level and encrypts traffic but carries no roles and has a heavy certificate lifecycle; JWT carries roles and audience and is verified offline but is hard to revoke; API keys are static and unscoped; RBAC is simple and auditable but coarse ("role explosion", cannot say "own"); ABAC is fine-grained but scattered; PBAC centralizes policies but needs an engine; ReBAC fits sharing graphs but needs a relationship store. Provide selection criteria for security architects (system size, rate of rule change, need for audit, ops maturity, latency budget, regulatory constraints).

---

## 5 · Keycloak realm specification

Deliver **`keycloak/realm-export.json`**, imported at startup (§6 Phase 1). Use `${VARIABLE}` placeholders for **every secret and password**: Keycloak resolves them from the container's environment at import (this was tested on 26.8.2 — see §11).

### 5.1 Realm settings

| Setting | Value |
|---|---|
| `realm` | `secure-shop` |
| `enabled` | `true` |
| `sslRequired` | `none` (dev over HTTP) |
| `registrationAllowed` | `false` |
| `accessTokenLifespan` | `300` (seconds) |
| `bruteForceProtected` | `true` |

### 5.2 Roles

| Type | Owner | Names |
|---|---|---|
| Realm roles | realm | `customer`, `admin` |
| Client roles | `inventory-service` | `stock-read`, `stock-write` |
| Client roles | `payment-service` | `payment-create`, `payment-read` |

### 5.3 Clients

| clientId | Type | Flows | `fullScopeAllowed` | Notes |
|---|---|---|---|---|
| `order-service` | confidential, secret `${ORDER_SERVICE_CLIENT_SECRET}` | **service accounts ON**; standard flow, implicit and direct grants OFF | **false** | optional scopes: `inventory-access`, `payment-access` |
| `inventory-service` | confidential (never used to log in) | **all flows OFF**, no service account | false | only owns client roles / is an audience |
| `payment-service` | same as above | all OFF | false | same |
| `postman-client` | **public** | **direct access grants (password) ON**, others OFF | **true** (so realm roles appear in the token) | optional scopes: `order-access`, `inventory-access`, `payment-access`. Used by Postman to log users in. Test-only. |
| `rogue-service` | confidential, secret `${ROGUE_SERVICE_CLIENT_SECRET}` | service accounts ON, others OFF | false | optional scopes: `inventory-access`, `payment-access`. **Has no roles.** Used for 403 tests. |

Set `defaultClientScopes` **explicitly** on every client (`basic`, `roles`, `profile`) instead of relying on realm defaults.

### 5.4 Users

| username | Password | Realm role | Notes |
|---|---|---|---|
| `alice` | `${ALICE_PASSWORD}` | `customer` | |
| `carol` | `${CAROL_PASSWORD}` | `customer` | second customer, for the ABAC test |
| `bob` | `${BOB_PASSWORD}` | `admin` | |
| `service-account-order-service` | — | — | `serviceAccountClientId=order-service`; **client roles:** `inventory-service`: `stock-read`, `stock-write`; `payment-service`: `payment-create` |
| `service-account-rogue-service` | — | — | `serviceAccountClientId=rogue-service`; **no roles** |

Human users **must** have `email`, `firstName`, `lastName`, `emailVerified=true` and non-temporary credentials; otherwise Keycloak's user profile blocks the password grant ("Account is not fully set up"). Tested: with these fields the login works.

### 5.5 Client scopes (the delicate part — read carefully)

**Design:** the **audience** of a token is decided by which *audience scope* is requested:

| Scope | Effect |
|---|---|
| `order-access` | adds `aud: order-service` |
| `inventory-access` | adds `aud: inventory-service` |
| `payment-access` | adds `aud: payment-service` |

Each is a client scope of protocol `openid-connect` with **one** protocol mapper of type `oidc-audience-mapper`, config: `included.client.audience=<service id>`, `access.token.claim=true`, `id.token.claim=false`, `introspection.token.claim=true`. Set attribute `include.in.token.scope=false`. (This part imported and issued the correct `aud` in testing.)

> [!WARNING]
> **Finding 1 (tested):** as soon as the realm JSON contains a `clientScopes` array, Keycloak does **not** create its built-in scopes. In the test, tokens had **no `sub` for users and no `realm_access`/`resource_access`**. You therefore **must define `basic`, `roles` and `profile` yourself** in the same array and list them in `defaultDefaultClientScopes`.
>
> **Most reliable way to get the exact definitions:** start a scratch Keycloak, create an empty realm (it gets the built-ins), run **Partial export** (`POST /admin/realms/<realm>/partial-export`), and copy these three scopes (remove the `id` fields):
> - `basic` — keep mapper `sub` (`oidc-sub-mapper`) (+ `auth_time` optional). **Without it, user tokens have no `sub` and the ABAC check cannot work.**
> - `roles` — keep mappers `realm roles` (`oidc-usermodel-realm-role-mapper`, claim `realm_access.roles`) and `client roles` (`oidc-usermodel-client-role-mapper`, claim `resource_access.${client_id}.roles`). **REMOVE the mapper `audience resolve`** (see Finding 3).
> - `profile` — keep only the mapper `username` (claim `preferred_username`). Drop the other mappers.
> - Drop `consent.screen.text` attributes (they contain `${…}` i18n keys that conflict with import placeholders).
>
> Check that the placeholder `${client_id}` inside `claim.name` survives the import untouched; otherwise the token will not contain `resource_access.<client>.roles` (verify in the Phase 1 gate).

> [!WARNING]
> **Finding 2 (tested, mechanism inferred):** in the first draft each audience scope also carried **role scope-mappings** (e.g. `inventory-access` → `stock-read`, `stock-write`). Result: for a caller that has none of those roles (the `rogue-service`), the scope was **not applied** and the token had **no `aud` at all** → the service would answer 401 instead of the intended 403. **Do not attach role scope-mappings to the audience scopes.** Audience scopes carry the audience mapper only.
>
> **Roles are granted through the client's own scope instead:** for `order-service` (which has `fullScopeAllowed=false`), define client-level scope mappings (realm JSON: `clientScopeMappings` keyed by the role-owning client, entries `{ "client": "order-service", "roles": [...] }`):
> - `inventory-service` → `stock-read`, `stock-write`
> - `payment-service` → `payment-create`
>
> Accepted trade-off: an `order-service` token contains both `resource_access.inventory-service` and `resource_access.payment-service` role lists, whichever audience scope was requested. This is harmless because **each service reads only its own entry and the `aud` check isolates the tokens**. Mention it in the report.

> [!WARNING]
> **Finding 3 (from Keycloak's own built-in definition):** the built-in `roles` scope contains an `audience resolve` mapper that adds `aud` for **every client whose roles appear in the token**. With the trade-off above it would put **both** `inventory-service` and `payment-service` in every service token and destroy the per-target isolation. That is why it is removed from our `roles` scope.

**If, after honest effort, per-target audiences cannot be made to work**, stop and report to the human. Do not silently fall back to a single multi-audience token.

### 5.6 Expected token contents (Phase 1 gate — verify by decoding real tokens)

| Token request | Must contain | Must NOT contain |
|---|---|---|
| `alice`, client `postman-client`, `scope=order-access` | `iss` = issuer URL, `aud` ∋ `order-service`, `sub`, `azp=postman-client`, `preferred_username=alice`, `realm_access.roles` ∋ `customer`, `exp-iat=300` | `aud` ∋ inventory/payment |
| `bob`, `postman-client`, `scope=inventory-access` | `aud` ∋ `inventory-service`, `realm_access.roles` ∋ `admin` | `aud` ∋ order/payment |
| `order-service` (client_credentials), `scope=inventory-access` | `aud` ∋ `inventory-service`, `azp=order-service`, `resource_access.inventory-service.roles` = `stock-read`, `stock-write` | `aud` ∋ `payment-service` |
| `order-service`, `scope=payment-access` | `aud` ∋ `payment-service`, `resource_access.payment-service.roles` ∋ `payment-create` | `aud` ∋ `inventory-service` |
| `rogue-service`, `scope=inventory-access` | `aud` ∋ `inventory-service`, `azp=rogue-service` | any `resource_access` roles |
| request made through the **internal** URL `http://keycloak:8080` (from another container) | the **same** `iss` as above (`http://localhost:8180/...`) | an issuer containing `keycloak:8080` |

Token request examples (replace values from `.env`):

```bash
# user (password grant). The scope parameter is MANDATORY: without it the token has no audience → 401 everywhere.
curl -s http://localhost:8180/realms/secure-shop/protocol/openid-connect/token \
  -d grant_type=password -d client_id=postman-client \
  -d username=alice -d password="$ALICE_PASSWORD" -d scope=order-access

# service (client credentials)
curl -s http://localhost:8180/realms/secure-shop/protocol/openid-connect/token \
  -d grant_type=client_credentials -d client_id=order-service \
  -d client_secret="$ORDER_SERVICE_CLIENT_SECRET" -d scope=inventory-access
```

Decode only the payload (middle part) of the JWT (base64url) to inspect claims.

---

## 6 · Implementation phases (with gates)

### Phase 0 — Baseline and housekeeping

1. Open the project, run `mvn -q -DskipTests package` at the root. Record whether it builds. Run `mvn -q test` once and record the baseline (the generated `*ApplicationTests` likely need a database and may fail — note it).
2. Create folders: `keycloak/`, `postman/`, `docs/` (report).
3. Ship an environment template with empty password and secret fields. Copy it to an ignored local `.env` and fill in local values.
4. For each business database, supply the same required Compose variable to PostgreSQL (`POSTGRES_PASSWORD`) and its Java service (`DB_PASSWORD`), e.g. `${ORDER_DB_PASSWORD:?Set ORDER_DB_PASSWORD}`. Set `spring.datasource.password=${DB_PASSWORD}` in all three services. For an existing PostgreSQL volume, use its existing password until you rotate the database role password.

**GATE 0:** Record the baseline build and tests. Verify Git ignores `.env`, inspect the Compose and Spring source files for literal passwords, and run `docker compose config --quiet` with the local values supplied.

### Phase 1 — Keycloak

1. **`docker-compose.yml`**: add `keycloak-db` (postgres:16, named volume `keycloak-db-data`, healthcheck like the other DBs, **no published port**) and `keycloak`:
   - image `quay.io/keycloak/keycloak:26.8.2` (if the tag does not exist, use `26.8`)
   - command `start-dev --import-realm`
   - ports `8180:8080`
   - volume `./keycloak:/opt/keycloak/data/import:ro`
   - environment: `KC_BOOTSTRAP_ADMIN_USERNAME`, `KC_BOOTSTRAP_ADMIN_PASSWORD`, `KC_HOSTNAME=http://localhost:8180` (**full URL**), `KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true`, `KC_DB=postgres`, `KC_DB_URL=jdbc:postgresql://keycloak-db:5432/keycloak`, `KC_DB_USERNAME`, `KC_DB_PASSWORD`, plus **every variable used as `${…}` in the realm JSON** (`ORDER_SERVICE_CLIENT_SECRET`, `ROGUE_SERVICE_CLIENT_SECRET`, `ALICE_PASSWORD`, `CAROL_PASSWORD`, `BOB_PASSWORD`)
   - `depends_on: keycloak-db: condition: service_healthy`
   - Do **not** add a Keycloak healthcheck (the image has no `curl`); services connect lazily (§10).
2. Write `keycloak/realm-export.json` following §5.
3. `docker compose up -d keycloak keycloak-db`, wait ~40 s, check logs for `Realm 'secure-shop' imported`.
4. Open `http://localhost:8180`, log into the admin console with the bootstrap admin, and **look** at: realm, clients, roles, users, client scopes (also useful for the presentation).

**GATE 1:** every row of the §5.6 table is satisfied by **real decoded tokens**. Record the decoded claims (without signature) in your final summary. Iterate on the JSON until they match.

> Reset procedure (document in README): the realm is imported **only if it does not exist**. After editing the JSON run `docker compose down -v` only on a disposable test stack (`-v` also deletes business database volumes) then `up` again.

### Phase 2 — Make the three services resource servers

**Dependencies** (each service `pom.xml`; versions managed by the Boot BOM):
- `org.springframework.boot:spring-boot-starter-security-oauth2-resource-server`
- test scope: `org.springframework.boot:spring-boot-starter-security-test`

> [!NOTE]
> Spring Boot 4 **renamed** the starters (`spring-boot-starter-oauth2-resource-server` is deprecated in favour of `…-security-oauth2-resource-server`). Use the new names. If a name does not resolve, check the Boot 4.2 reference for the exact artifactId.

**Per service**, create package `com.issec.<service>.security` with:

1. **`SecurityConfig`** (`@Configuration`, `@EnableWebSecurity`):
   - stateless sessions; CSRF disabled (justified: no cookies/sessions, bearer tokens only — mention in report);
   - `authorizeHttpRequests`: first `dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()` (so Spring Boot's `/error` dispatch is not blocked), then the rules of §4.7 using `requestMatchers(HttpMethod, pattern)` + `hasRole`/`hasAnyRole`, finally `anyRequest().denyAll()`;
   - `oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter)))` with custom `authenticationEntryPoint` and `accessDeniedHandler`;
   - Spring Security 7 uses the lambda DSL only (no `.and()`).
2. **`JwtDecoder` bean** built from `NimbusJwtDecoder.withJwkSetUri(<jwk-set-uri>)` with a validator = default validators **with issuer** (`JwtValidators.createDefaultWithIssuer(issuer)`, which includes expiry) **plus an audience validator** (the `aud` claim must contain this service's id). **Use an explicit `JwtDecoder` bean** rather than `issuer-uri` auto-discovery: the issuer (`localhost:8180`) differs from the URL the containers use to reach Keycloak (`keycloak:8080`), so discovery would fail or mismatch.
3. **`JwtAuthenticationConverter`** with a custom authorities converter: realm roles from `realm_access.roles` → `ROLE_<role>`; client roles from `resource_access.<this service id>.roles` → `ROLE_<role>`. Parse claims defensively (missing/null/not a list → no authorities).
4. **401 / 403 handlers** returning JSON (`application/json`, Problem-Details style: `type`, `title`, `status`, `detail`) and, for 401, the header `WWW-Authenticate: Bearer`. Never echo the token or internal exception messages.

`application.properties` additions (per service; values in §7): `security.jwt.jwk-set-uri`, `security.jwt.issuer`, `security.jwt.audience` (`order-service` / `inventory-service` / `payment-service`). Provide `localhost` defaults like the existing `${VAR:default}` style.

**Order Service only (ABAC, §4.8):** add `ownerId` to `Order`; pass `jwt.getSubject()` from the controller to `OrderService.create`; add the owner check in `findById`.

Reference sketch (not compile-tested — adapt, do not paste blindly):

```java
@Bean
JwtDecoder jwtDecoder(@Value("${security.jwt.jwk-set-uri}") String jwkSetUri,
                      @Value("${security.jwt.issuer}") String issuer,
                      @Value("${security.jwt.audience}") String audience) {
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
    OAuth2TokenValidator<Jwt> audienceValidator = new JwtClaimValidator<List<String>>(
            JwtClaimNames.AUD, aud -> aud != null && aud.contains(audience));
    decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(issuer), audienceValidator));
    return decoder;
}
```

Before Gate 2, pass the issuer and internal JWKS URL from section 7.2 to all three containers. Test successful reads directly against the services. The full order workflow is tested in Phase 3.

**GATE 2** (compose up everything, `docker compose up -d --build`; services can reach Keycloak at `http://keycloak:8080`): with real tokens from Phase 1,
- any endpoint without token → **401** (JSON body + `WWW-Authenticate`);
- garbage token → 401;
- a token with the wrong audience → 401;
- valid token + wrong role → **403**;
- valid token + right role → 2xx;
- an unknown path with a valid token → 403 (deny by default), not a 500.

### Phase 3 — Order Service as an OAuth2 client (token for Feign)

**Dependency (Order only):** `org.springframework.boot:spring-boot-starter-security-oauth2-client`.

1. Properties (§7): one `provider` `keycloak` with an explicit **`token-uri`** (no `issuer-uri` → no discovery at startup), and **two registrations** on the same Keycloak client `order-service`:
   - `order-to-inventory` → `scope=inventory-access`
   - `order-to-payment` → `scope=payment-access`
   - both `authorization-grant-type=client_credentials`, `client-id=order-service`, `client-secret=${ORDER_SERVICE_CLIENT_SECRET}` (no default for the secret).
2. A `OAuth2AuthorizedClientManager` bean of type `AuthorizedClientServiceOAuth2AuthorizedClientManager` (built with `OAuth2AuthorizedClientProviderBuilder.builder().clientCredentials().build()`), which works outside an interactive user session and **caches the token until near expiry**.
3. A Feign `RequestInterceptor` per client that calls `manager.authorize(OAuth2AuthorizeRequest.withClientRegistrationId(<id>).principal("order-service").build())` and sets `Authorization: Bearer <token>`. If the result is `null`, throw an explicit exception (it becomes a 502 through the existing `FeignErrorHandler`).
4. Attach each interceptor to its Feign client via `@FeignClient(..., configuration = X.class)`. **The configuration class must NOT be annotated `@Configuration`/`@Component` and must not be component-scanned**, otherwise it applies to *all* Feign clients and the Inventory token would be sent to Payment (see §10).
5. Order Service's own `SecurityConfig` must **not** enable `oauth2Login`/`oauth2Client()` filter features: it is only a resource server + token fetcher.
6. Keep `FeignErrorHandler`. A 401/403 from a downstream service shows up as the existing generic **502**; make sure the message does not leak tokens, and log (at WARN, without the token) which downstream returned 401/403.

Pass the internal token URL and required Order client secret from section 7.2 to the Order container before testing.

**GATE 3:** with alice's token (`scope=order-access`):
`POST /api/orders {"productId":1,"quantity":2}` → **201, status `CONFIRMED`** (this proves the whole chain: user token → Order → service token → Inventory → service token → Payment);
`{"productId":3,"quantity":1}` → 201 `OUT_OF_STOCK`; `{"productId":1,"quantity":5}` → 201 `PAYMENT_FAILED` and stock restored. Check the logs: Keycloak is called a few times in total, **not once per request** (token cache works).

### Phase 4 — Remaining hardening (compose and secrets)

1. Remove published ports from the three business databases. Keep the local API and Keycloak ports and the environment mappings introduced in Phases 0 through 3.
2. Make sure no secret remains in any tracked file (`grep -ri "password\|secret"` the repo, ignoring `.env`).

**GATE 4:** Run `docker compose config --quiet`, verify the databases have no published ports, and repeat the end-to-end order check on a fresh disposable Compose stack.

### Phase 5 — Automated tests

See §8. **GATE 5:** `mvn -q test` passes at the root; the Postman collection runs green against the live stack.

### Phase 6 — README and report

See §9. **GATE 6:** a fresh reader can start the system from the README alone; the report covers every point of the brief.

### Phase 7 — Archive

Zip the project: root `pom.xml`, 3 modules, `docker-compose.yml`, `.env.example`, `keycloak/`, `postman/`, `docs/`, README, report. Exclude `target/`, `.idea/`, `*.iml`, `.env`, logs. **GATE 7:** unzip in an empty folder → `File → Open` on the root `pom.xml` works in IntelliJ (3 modules imported); copy the template to `.env`, fill in local credentials, and verify `docker compose up -d --build` works.

---

## 7 · Configuration reference

### 7.1 `.env.example` (copy to `.env`; dev values only)

```dotenv
# --- Keycloak admin (bootstrap) ---
KEYCLOAK_ADMIN=admin
KEYCLOAK_ADMIN_PASSWORD=

# --- Keycloak database ---
KEYCLOAK_DB_PASSWORD=

# --- Service databases ---
INVENTORY_DB_PASSWORD=
PAYMENT_DB_PASSWORD=
ORDER_DB_PASSWORD=

# --- OAuth2 client secrets (used by Keycloak import AND by order-service) ---
ORDER_SERVICE_CLIENT_SECRET=
ROGUE_SERVICE_CLIENT_SECRET=

# --- Demo users (dev only) ---
ALICE_PASSWORD=
CAROL_PASSWORD=
BOB_PASSWORD=
```

> Leave template credentials empty. Copy the template to `.env` and set local values before starting Compose. Map them in compose (`KC_BOOTSTRAP_ADMIN_USERNAME: ${KEYCLOAK_ADMIN}`, `DB_PASSWORD: ${INVENTORY_DB_PASSWORD}`, …). Also pass `POSTGRES_PASSWORD` to each DB container from the same variables.

### 7.2 Environment variables of the services (set in compose)

| Variable | inventory | payment | order | Value in Docker |
|---|---|---|---|---|
| `KEYCLOAK_JWK_SET_URI` | ✔ | ✔ | ✔ | `http://keycloak:8080/realms/secure-shop/protocol/openid-connect/certs` |
| `KEYCLOAK_ISSUER` | ✔ | ✔ | ✔ | `http://localhost:8180/realms/secure-shop` |
| `KEYCLOAK_TOKEN_URI` | | | ✔ | `http://keycloak:8080/realms/secure-shop/protocol/openid-connect/token` |
| `ORDER_SERVICE_CLIENT_SECRET` | | | ✔ | from `.env` |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | ✔ | ✔ | ✔ | already present; password from `.env` |

### 7.3 `application.properties` keys to add

```properties
# --- all three services (audience differs) ---
security.jwt.jwk-set-uri=${KEYCLOAK_JWK_SET_URI:http://localhost:8180/realms/secure-shop/protocol/openid-connect/certs}
security.jwt.issuer=${KEYCLOAK_ISSUER:http://localhost:8180/realms/secure-shop}
# Set this to the ID of the current service.
security.jwt.audience=inventory-service

# --- order-service only ---
spring.security.oauth2.client.provider.keycloak.token-uri=${KEYCLOAK_TOKEN_URI:http://localhost:8180/realms/secure-shop/protocol/openid-connect/token}

spring.security.oauth2.client.registration.order-to-inventory.provider=keycloak
spring.security.oauth2.client.registration.order-to-inventory.client-id=order-service
spring.security.oauth2.client.registration.order-to-inventory.client-secret=${ORDER_SERVICE_CLIENT_SECRET}
spring.security.oauth2.client.registration.order-to-inventory.authorization-grant-type=client_credentials
spring.security.oauth2.client.registration.order-to-inventory.scope=inventory-access

spring.security.oauth2.client.registration.order-to-payment.provider=keycloak
spring.security.oauth2.client.registration.order-to-payment.client-id=order-service
spring.security.oauth2.client.registration.order-to-payment.client-secret=${ORDER_SERVICE_CLIENT_SECRET}
spring.security.oauth2.client.registration.order-to-payment.authorization-grant-type=client_credentials
spring.security.oauth2.client.registration.order-to-payment.scope=payment-access
```

---

## 8 · Test plan

### 8.1 Live matrix (Postman collection `postman/secure-shop.postman_collection.json`)

Collection variables: `keycloak`, `order`, `inventory`, `payment` base URLs, plus local Postman environment variables populated from `.env`. A first folder **"Get tokens"** requests all tokens with a test script that saves each in a collection variable:

| Token | Request |
|---|---|
| `T_alice_order` | password grant, alice, `scope=order-access` |
| `T_carol_order` | carol, `order-access` |
| `T_bob_order` | bob, `order-access` |
| `T_alice_inv` / `T_bob_inv` | alice / bob, `scope=inventory-access` |
| `T_bob_pay` | bob, `scope=payment-access` |
| `T_svc_inv` / `T_svc_pay` | order-service client credentials, `inventory-access` / `payment-access` |
| `T_rogue_inv` / `T_rogue_pay` | rogue-service client credentials |

Every request below has Postman test assertions on the status code (and on the JSON `status` where noted):

| ID | Request | Token | Expected |
|---|---|---|---|
| T01 | `POST {order}/api/orders {"productId":1,"quantity":2}` | alice | **201**, `status=CONFIRMED` |
| T02 | same | none | **401** |
| T03 | same | `Bearer abc` (garbage) | **401** |
| T04 | same | alice's token with one payload character altered | **401** |
| T05 | same | token with wrong audience: `T_svc_pay` sent to Inventory `POST /api/products/1/reserve` | **401** |
| T06 | `POST {order}/api/orders` | `T_bob_inv` (aud inventory) | **401** |
| T07 | `GET {order}/api/orders` | alice | **403** |
| T08 | `GET {order}/api/orders` | bob | **200** |
| T09 | `GET {order}/api/orders/{id}` (order created by alice in T01) | alice | **200** |
| T10 | same | carol | **404** (ABAC) |
| T11 | same | bob | **200** |
| T12 | `POST {inventory}/api/products/1/reserve {"quantity":1}` | `T_rogue_inv` | **403** |
| T13 | `POST {payment}/api/payments {"orderId":999,"amount":10}` | `T_rogue_pay` | **403** |
| T14 | same payment request | `T_svc_pay` | **201** |
| T15 | `POST {inventory}/api/products/1/reserve {"quantity":1}` | `T_svc_inv` | **200** |
| T16 | `POST {inventory}/api/products {"name":"X","price":10,"quantity":5}` | `T_alice_inv` | **403** |
| T17 | same | `T_bob_inv` | **201** |
| T18 | `GET {inventory}/api/products` | `T_alice_inv` | **200** |
| T19 | `POST {inventory}/api/products/1/reserve` | `T_alice_inv` | **403** |
| T20 | `GET {payment}/api/payments/order/999` | `T_svc_pay` | **403** (service account has no `payment-read`) |
| T21 | same | `T_bob_pay` | **200** |
| T22 | `POST {order}/api/orders {"productId":3,"quantity":1}` | alice | **201**, `status=OUT_OF_STOCK` |
| T23 | `POST {order}/api/orders {"productId":1,"quantity":5}` | alice | **201**, `status=PAYMENT_FAILED` |
| T24 | `GET {order}/api/orders/99999` | bob | **404** |

**Manual expiry test (T25):** get alice's token, wait more than 5 minutes (or temporarily set `accessTokenLifespan` to 60 in the realm), call `POST /api/orders` → **401**; document it in the README (screenshot for the report).

> Stock is consumed by tests (Laptop starts at 10). The seed runs only on an empty table; to reset, `docker compose down -v`.

### 8.2 JUnit tests (`mvn test`, no running Keycloak or database)

Using `spring-security-test` (`jwt()` request post-processor with explicit authorities) and a mocked service layer:

- **Inventory:** no auth → 401; `stock-read` can `GET availability` but gets 403 on `reserve`; `stock-write` can `reserve`; `customer` gets 403 on `POST /api/products`; `admin` gets 201.
- **Payment:** `payment-create` can `POST`; `customer` gets 403; `payment-read` can `GET`.
- **Order:** customer can `POST`; customer gets 403 on `GET /api/orders`; ABAC: owner 200, other customer 404, admin 200.
- **Unit tests** of the audience validator (accepts own audience, rejects another, rejects missing) and of the authorities converter (realm roles + own client roles, ignores other services' roles, tolerates missing claims).

> [!NOTE]
> In Spring Boot 4 the test annotations moved with the modularization (e.g. `@WebMvcTest` lives in a new package, and `@MockBean` was replaced by `@MockitoBean`). Follow compile errors / the Boot 4.0 migration guide. If the generated `*ApplicationTests.contextLoads` need a database, make them not depend on it (or disable them with a clear reason) and state it in the summary.

---

## 9 · Deliverables: README, report, archive

### 9.1 README (French) — rewrite

Sections: project goal; architecture diagram (reuse §3.1); technologies; **prerequisites** (Docker, Java 17 + IntelliJ to browse); **launch** (`cp .env.example .env`, fill in local credentials, `docker compose up -d --build`, wait ~40 s for Keycloak); **Keycloak access** (console URL, admin from `.env`); **accounts table** (users, roles, clients — passwords are in `.env`); **how to get a token** (curl examples with the mandatory `scope`); **permission matrix** (§4.7); **tests** (Postman, `mvn test`, the T25 expiry test); **reset** (`docker compose down -v`); **troubleshooting** (§10); **limits**. State clearly that the system is run with Docker Compose (DB ports are not published).

### 9.2 Report (French) — `docs/RAPPORT.md` (+ export to PDF if tooling allows; otherwise Markdown)

Must answer the brief («solutions existantes, architecture du module, fonctionnement des composants, avantages, inconvénients, installation et configuration»):

1. Introduction: Zero Trust, authentification vs autorisation.
2. **Solutions existantes** — mTLS, API keys, JWT, OAuth 2.0 / OIDC, jetons opaques: principe, avantages, inconvénients (use §4.10).
3. **Modèles de contrôle d'accès** — RBAC, ABAC, PBAC, ReBAC: principe, exemple dans notre boutique, avantages, inconvénients, **critères de décision pour un architecte**, technologies nécessaires (OPA/Cedar, OpenFGA/SpiceDB).
4. **Choix retenus et justification** — Keycloak + OAuth2 Client Credentials + JWT + RBAC (+ démonstration ABAC).
5. **Architecture** — diagrammes (§3.1, §4.4, §4.5, §4.6), rôle de chaque composant (Keycloak, realm, clients, rôles realm vs rôles client, service account, audience, JWKS, filtre Spring).
6. **Installation et configuration** — compose, `.env`, import du realm, configuration Spring de chaque service, intercepteur Feign (with screenshots of the Keycloak console and decoded tokens).
7. **Tests et résultats** — table T01–T25 with the actual results.
8. **Limites et perspectives** — §4.9 residual risks, F6–F9, mTLS via service mesh, secrets manager, DB TLS, gateway, production-grade Keycloak (HTTPS, not `start-dev`).
9. Conclusion. Sources/références.

---

## 10 · Known pitfalls (read before coding)

| # | Pitfall | What to do |
|---|---|---|
| 1 | **Boot 4 renamed starters** | Use `spring-boot-starter-security-oauth2-resource-server` / `…-client` / `…-security-test` |
| 2 | **Realm import skips an existing realm** (strategy `IGNORE_EXISTING`) | After JSON edits: `docker compose down -v`, then `up` |
| 3 | **Custom `clientScopes` removes Keycloak's built-ins** (tested) | Define `basic`, `roles`, `profile` yourself (§5.5) |
| 4 | **Role scope-mappings on an audience scope** make the scope disappear for callers without those roles (tested: rogue token had no `aud`) | Audience scopes = audience mapper only (§5.5) |
| 5 | **`audience resolve` mapper** puts every role-owning client in `aud` | Removed from our `roles` scope |
| 6 | **Missing `sub`** in user tokens | Needs the `basic` scope (tested) |
| 7 | **User profile** blocks password grant if `email/firstName/lastName` are missing | Set them (§5.4) |
| 8 | **`scope` parameter forgotten** in Postman → token without `aud` → 401 everywhere | Always send `scope=<service>-access` |
| 9 | **Issuer mismatch** (`localhost:8180` from the host vs `keycloak:8080` inside Docker) | `KC_HOSTNAME=http://localhost:8180` + `KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true`; services use explicit `jwk-set-uri` + fixed `issuer` string; Order uses explicit `token-uri` |
| 10 | **`issuer-uri` triggers discovery at startup** and fails if Keycloak is not ready | Don't use it; JWKS and token endpoint are fetched lazily, so start order is not critical |
| 11 | **Keycloak slow to start** (~15–40 s) | README: wait before the first token; Order's first call may return 502 until Keycloak is up |
| 12 | **Feign configuration class annotated `@Configuration`** applies to every Feign client | Keep it plain (no stereotype) and reference it from `@FeignClient(configuration=…)` |
| 13 | **`${…}` in the realm JSON** is substituted from environment variables | Pass every placeholder variable to the Keycloak container; check `${client_id}` in `claim.name` survives |
| 14 | **`/error` dispatch** is secured by default → 404/409 bodies turn into 401/403 | `dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()` |
| 15 | **Role name collisions** between realm and client roles | Names are unique (§4.7); keep them so |
| 16 | **Maven Docker build** uses `dependency:go-offline` | New dependencies are fine; rebuild images with `--build` |
| 17 | **`.env` missing** → compose fails | `${VAR:?}` gives an explicit error; README says `cp .env.example .env` |

---

## 11 · What was verified and what was not

This plan was written in a sandbox **without access to Docker Hub/quay.io or Maven Central**. A real Keycloak **26.8.2** (GitHub tarball, Java 21) was run with a draft realm JSON. Be explicit in your final summary about what *you* verified.

| Item | Status |
|---|---|
| Realm JSON with `${ENV}` placeholders imports cleanly; secrets/passwords resolved | ✅ tested |
| Password grant for `alice` with `email/firstName/lastName` works on a public client | ✅ tested |
| Client Credentials with the substituted secret works; `exp−iat = 300` | ✅ tested |
| Audience mapper per scope yields the right `aud` for `order-service` | ✅ tested |
| `iss` = `http://localhost:8180/realms/secure-shop` with `KC_HOSTNAME` full URL | ✅ tested (token requested via localhost) |
| Defining `clientScopes` drops built-ins (no `sub` for users, no roles) | ✅ observed → Finding 1 |
| Audience scope with role scope-mappings is not applied for a roleless caller (rogue: no `aud`) | ✅ observed → Finding 2 (mechanism inferred) |
| Built-in `basic`/`roles`/`profile` definitions (mapper names and config) | ✅ read from a real partial export |
| Boot 4 starter names | ✅ confirmed in the Boot 4 migration material |
| Keycloak hostname options for Keycloak 26 (`KC_HOSTNAME` as full URL + `KC_HOSTNAME_BACKCHANNEL_DYNAMIC`) | ✅ confirmed in documentation; ⚠️ internal-URL token issuer **not yet tested** |
| **Corrected realm design** (§5.5: audience scopes without role mappings, roles via the client's own scope, `roles` scope without `audience resolve`) | ⚠️ **NOT tested** — verify in Gate 1 |
| `resource_access.<client>.roles` and `realm_access.roles` actually present with the custom `roles` scope; `${client_id}` placeholder survives | ⚠️ **NOT tested** |
| Keycloak on PostgreSQL, `docker compose` file, image tag `26.8.2` on quay.io | ⚠️ **NOT tested** |
| All Spring/Java code and snippets (Maven Central unreachable) | ⚠️ **NOT compiled or run** |
| Postman collection, JUnit tests | ⚠️ not written yet |

---

## 12 · Final checklist

- [ ] Gate 0–7 all passed; results recorded
- [ ] Realm imports from `keycloak/realm-export.json` on a clean `docker compose up`; all §5.6 token checks pass
- [ ] Each of the 3 services validates signature, expiry, issuer and **audience**; roles mapped from `realm_access` and own `resource_access`
- [ ] Deny by default; 401/403 JSON; `WWW-Authenticate` on 401
- [ ] Order Service fetches and caches one token per target service and attaches it via a Feign interceptor scoped to each client
- [ ] ABAC: carol cannot read alice's order; bob can
- [ ] Postman T01–T24 green; T25 manual expiry test documented; `mvn test` green
- [ ] No hardcoded secret anywhere; `.env` ignored; `.env.example` shipped; DB ports not published; Keycloak has its own PostgreSQL
- [ ] README (French) complete; report (French) complete and covers every point of the brief
- [ ] `PLAN.md` rewritten to the real final state
- [ ] Archive imports in IntelliJ from the root `pom.xml`; contains no `target/`, `.idea/`, `.env`, logs, secrets
- [ ] Final summary written: what was done, gate results, what could not be verified

<div align="center">

**End of plan — good luck, and remember: if the real system disagrees with this document, report it, don't guess.**

</div>
