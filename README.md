# FactureStock — application à microservices (SOA)

Mini-projet *Architecture SOA et Services Web* — Faculté des Sciences de Monastir, 2026
Auteur : Choueib Ben Fraj — Encadrante : Dr. Ing. Ghada Feki

## 1. Sujet

FactureStock est une application de facturation avec gestion de stock pour une petite entreprise : on gère des clients et des produits, on établit des factures dont les taxes sont calculées et dont le stock est décrémenté, puis on télécharge la facture en PDF (généré côté interface).

Le domaine est découpé en trois services métier autonomes, chacun avec **sa propre base de données**, derrière une **API Gateway** qui est le seul point d'entrée.

## 2. Architecture

```mermaid
flowchart LR
    U[Navigateur React :5173] --> G[API Gateway :8080 - validation JWT]
    G -->|REST /api/v1| I[invoice-service - REST]
    I -->|gRPC + deadline| S[stock-service - gRPC :9090]
    I -->|SOAP + timeouts| T[tax-service - SOAP :8082/ws]
    I --- DBI[(invoice-db)]
    S --- DBS[(stock-db)]
    T --- DBT[(tax-db)]
```

| Service | Style | Justification du choix | Stockage |
|---|---|---|---|
| `api-gateway` | Spring Cloud Gateway | Point d'entrée unique : routage, vérification du JWT avant tout appel, CORS, timeouts | aucun |
| `invoice-service` | **REST** `/api/v1` | Exposé aux clients web : ressources clients, produits, factures ; orchestre les deux appels internes | PostgreSQL `invoice-db` |
| `stock-service` | **gRPC** | Échange interne performant et fortement typé : réservation atomique du stock, flux (streaming) des niveaux de stock | PostgreSQL `stock-db` |
| `tax-service` | **SOAP** contract-first | Simule un système partenaire / hérité (administration fiscale) : validation du matricule fiscal et calcul des taxes | PostgreSQL `tax-db` |

**Appels entre services (deux protocoles différents)** : `invoice-service` → `stock-service` en **gRPC** ; `invoice-service` → `tax-service` en **SOAP** (`WebServiceTemplate`).

**Création d'une facture** : 1) calcul des taxes (SOAP) → 2) réservation du stock, tout ou rien (gRPC) → 3) enregistrement de la facture. Si l'enregistrement échoue après la réservation, le stock est restitué (compensation `ReleaseStock`).

## 3. Prérequis

- Docker Desktop (ou Docker Engine) avec Docker Compose v2.
- Ports libres : 5173, 8080, 8081, 8082, 9090.
- Pour lancer les tests uniquement : JDK 17 ou plus récent (le Maven Wrapper est fourni) et Docker démarré (Testcontainers).

## 4. Lancement (une seule commande)

```bash
git clone https://github.com/BFChoueib/facturestock-soa.git
cd facturestock-soa
cp .env.example .env          # Windows PowerShell : Copy-Item .env.example .env
# éditer .env et choisir les valeurs (aucun secret n'est dans le dépôt)
docker compose up -d --build
docker compose ps             # attendre que les 8 conteneurs soient "healthy"
```

Le premier démarrage prend 5 à 15 minutes (téléchargement des images et des dépendances Maven). Ensuite, ouvrir http://localhost:5173 et se connecter avec `ADMIN_USERNAME` / `ADMIN_PASSWORD` du fichier `.env`.

Arrêt : `docker compose down` (garde les données) ou `docker compose down -v` (supprime aussi les volumes : retour à un état vierge).

Fichier `.env` (modèle : `.env.example`) :

| Variable | Rôle |
|---|---|
| `DB_PASSWORD` | Mot de passe des trois bases PostgreSQL |
| `JWT_SECRET` | Secret de signature des JWT, au moins 32 caractères |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | Compte administrateur créé au premier démarrage |

## 5. Ports et URL

| Élément | URL / adresse |
|---|---|
| Interface web (React) | http://localhost:5173 |
| API Gateway (point d'entrée REST) | http://localhost:8080 |
| Documentation OpenAPI (Swagger UI) | http://localhost:8080/swagger-ui.html |
| Spécification OpenAPI (JSON) | http://localhost:8080/v3/api-docs |
| Santé de la gateway | http://localhost:8080/actuator/health |
| État des circuit breakers | http://localhost:8080/actuator/circuitbreakers |
| stock-service gRPC (réflexion activée, sans TLS) | `localhost:9090` |
| stock-service santé | http://localhost:8081/actuator/health |
| tax-service SOAP | http://localhost:8082/ws |
| tax-service WSDL (généré depuis l'XSD) | http://localhost:8082/ws/tax.wsdl |
| tax-service santé | http://localhost:8082/actuator/health |

`invoice-service` et les bases de données ne sont pas publiés : on n'y accède que par la gateway ou le réseau Docker `facturestock-net`. Les ports 8081, 8082 et 9090 sont publiés uniquement pour pouvoir tester gRPC et SOAP pendant la démonstration.

## 6. Exemples d'appels

Scénarios complets (REST, gRPC, SOAP, pannes simulées) : [`docs/manual-tests.md`](docs/manual-tests.md).

```bash
# 1) Connexion : renvoie un JWT
curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"VOTRE_MOT_DE_PASSE"}'

# 2) Sans jeton : refusé par la gateway (401)
curl -i http://localhost:8080/api/v1/clients

# 3) Avec jeton : liste des clients (200)
curl -s http://localhost:8080/api/v1/clients -H "Authorization: Bearer <TOKEN>"
```

```bash
# gRPC (grpcurl, réflexion activée)
grpcurl -plaintext localhost:9090 list
grpcurl -plaintext -d '{"product_id":1}' localhost:9090 facturestock.stock.v1.StockService/GetStock
```

## 7. Contrats

Dossier [`docs/contracts`](docs/contracts) :

| Fichier | Contrat |
|---|---|
| `openapi.json` | REST (OpenAPI 3) |
| `stock.proto` | gRPC (package versionné `facturestock.stock.v1`) |
| `tax.xsd` | SOAP, écrit **avant** le code (voir l'historique Git : le commit de l'XSD précède celui du code) |
| `tax.wsdl` | SOAP, généré à partir de l'XSD par Spring Web Services |

Les classes Java des services gRPC et SOAP sont **générées** à partir de ces contrats au moment du build Maven.

## 8. Tests

```bash
cd stock-service && ./mvnw test      # Windows : .\mvnw.cmd test   (16 tests)
cd tax-service   && ./mvnw test      # Windows : .\mvnw.cmd test   (26 tests)
```

Sous Linux ou macOS, si `./mvnw` n'est pas exécutable, utiliser `sh mvnw test` ou `mvn test`.

| Service | Tests unitaires (logique métier, dépôts simulés) | Test d'intégration |
|---|---|---|
| stock-service | `StockLevelServiceTest` : réservation tout ou rien, doublons, stock insuffisant, restitution | `StockGrpcIntegrationTest` : vrais appels gRPC (unaire et streaming) et codes de statut, sur un vrai PostgreSQL |
| tax-service | `TaxIdValidatorTest`, `TaxCalculationServiceTest` : format du matricule, taux, totaux, droit de timbre, faults | `TaxSoapIntegrationTest` : vraies requêtes SOAP, SOAP Faults, WSDL généré, sur un vrai PostgreSQL |

Les tests d'intégration utilisent **Testcontainers** : un conteneur PostgreSQL éphémère est démarré pour le test (Docker doit être lancé).

## 9. Résilience

| Mécanisme | Valeur | Où |
|---|---|---|
| Deadline gRPC | 2 s | chaque appel `invoice-service` → `stock-service` |
| Timeouts SOAP | connexion 2 s, lecture 3 s | chaque appel `invoice-service` → `tax-service` |
| Timeouts gateway | connexion 2 s, réponse 30 s | gateway → `invoice-service` |
| Retry avec backoff exponentiel | 3 essais (300 ms puis 600 ms), erreurs techniques seulement | stock et tax (Resilience4j) |
| Circuit breaker | fenêtre de 6 appels, ouverture à 50 % d'échecs, 10 s avant nouvel essai | stock et tax (Resilience4j) |
| Repli (fallback) stock | réponse propre `503`, aucune facture à moitié créée | création de facture |
| Repli (fallback) tax | calcul local au taux standard (mode dégradé, journalisé) : la facturation continue | création de facture |
| Compensation | restitution du stock si l'enregistrement échoue | création de facture |

Les refus métier (stock insuffisant, produit inconnu…) ne sont ni rejoués ni comptés comme des pannes.

**Démonstration d'une panne simulée :**

```bash
docker compose stop stock-service   # créer une facture : 503, puis circuit "OPEN" sur /actuator/circuitbreakers
docker compose start stock-service  # attendre ~30 s : les factures repassent en 201
docker compose stop tax-service     # créer une facture : 201 en mode dégradé (voir les logs d'invoice-service)
docker compose start tax-service
```

## 10. Cloud-native

- **Configuration externalisée** : URL, ports et identifiants sont injectés par variables d'environnement (`docker-compose.yml` + `.env`). Aucun secret dans le dépôt (`.env` est ignoré par Git, `.env.example` sert de modèle).
- **Services sans état** : l'état est dans les bases ; l'authentification est un JWT.
- **Logs** sur la sortie standard (`docker compose logs <service>`).
- **Santé** : Spring Boot Actuator sur chaque service, utilisé par les `healthcheck` Docker.
- **Découverte de services** par le DNS de Docker Compose (`stock-service`, `tax-service`, `invoice-db`…).
- **Docker** : un `Dockerfile` multi-stage par service (build Maven puis image JRE 17 légère, utilisateur non root), réseau dédié, un volume par base, `depends_on` avec `service_healthy` pour l'ordre de démarrage.

## 11. Fonctionnalités bonus

- **Sécurité JWT sur la gateway** : la signature et l'expiration du jeton sont vérifiées par la gateway avant tout routage (401 sans jeton valide). Le jeton est émis par `invoice-service` (`/api/v1/auth/login`).
- **Testcontainers** : tous les tests d'intégration s'exécutent sur un vrai PostgreSQL éphémère.

## 12. Structure du dépôt

```
facturestock-soa/
├── api-gateway/          Spring Cloud Gateway + JWT
├── invoice-service/      service REST (clients, produits, factures) + clients gRPC et SOAP
├── stock-service/        service gRPC (stock.proto)
├── tax-service/          service SOAP (tax.xsd)
├── frontend/             interface React (servie par nginx)
├── docs/                 contrats et tests manuels
├── docker-compose.yml
└── .env.example
```

## 13. Limites et pistes d'amélioration

- Le secret JWT (HS256) est partagé entre la gateway et `invoice-service` ; une paire de clés asymétriques ou un serveur d'identité (OAuth2) serait préférable.
- Les appels gRPC internes ne sont pas chiffrés (TLS) et `stock-service` n'authentifie pas ses appelants : il est supposé n'être joignable que sur le réseau interne.
- Les schémas de base sont créés par Hibernate (`ddl-auto=update`) ; des migrations Flyway seraient plus sûres en production.
- Le contrôle du matricule fiscal et les taux de taxe sont simulés.
- Pistes : messagerie asynchrone (événement « facture créée »), traçage distribué (OpenTelemetry), déploiement Kubernetes.