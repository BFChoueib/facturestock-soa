# Tests manuels

Prérequis : la pile tourne (`docker compose up -d --build`, tous les conteneurs `healthy`) et la base est vierge (les premiers identifiants valent 1). Remplacer `VOTRE_MOT_DE_PASSE` par la valeur de `ADMIN_PASSWORD` du fichier `.env`.

## 1. REST via la gateway

### bash (Linux, macOS, Git Bash, WSL)

```bash
# Connexion et récupération du jeton
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"VOTRE_MOT_DE_PASSE"}' | sed -E 's/.*"token":"([^"]+)".*/\1/')

# Sans jeton -> 401 (refusé par la gateway)
curl -i http://localhost:8080/api/v1/clients

# Créer un client -> 201 + en-tête Location
curl -i -X POST http://localhost:8080/api/v1/clients \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"Sami","email":"sami@example.com","phone":"22123456"}'

# Client invalide -> 400 avec la liste des champs en erreur
curl -i -X POST http://localhost:8080/api/v1/clients \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"","email":"abc"}'

# Client inconnu -> 404
curl -i http://localhost:8080/api/v1/clients/9999 -H "Authorization: Bearer $TOKEN"

# Créer un produit (le stock est enregistré dans stock-service en gRPC) -> 201
curl -i -X POST http://localhost:8080/api/v1/products \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"Laptop","price":1000,"stock":10}'

# Créer une facture (appel SOAP puis appel gRPC) -> 201
# total attendu pour 2 x 1000 : 2000 + 19 % + 1 de droit de timbre = 2381
curl -i -X POST http://localhost:8080/api/v1/invoices \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"clientId":1,"lines":[{"productId":1,"quantity":2}]}'

# Stock insuffisant -> 409, et le stock ne change pas
curl -i -X POST http://localhost:8080/api/v1/invoices \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"clientId":1,"lines":[{"productId":1,"quantity":1000}]}'

# Le stock du produit a baissé (valeur lue en gRPC streaming) : 8
curl -s http://localhost:8080/api/v1/products -H "Authorization: Bearer $TOKEN"
```

### PowerShell (Windows)

```powershell
$token = (Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/auth/login `
  -ContentType application/json `
  -Body '{"username":"admin","password":"VOTRE_MOT_DE_PASSE"}').token

Invoke-RestMethod -Uri http://localhost:8080/api/v1/clients -Headers @{Authorization="Bearer $token"}

Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/invoices `
  -Headers @{Authorization="Bearer $token"} -ContentType application/json `
  -Body '{"clientId":1,"lines":[{"productId":1,"quantity":2}]}'
```

## 2. gRPC (grpcurl, réflexion activée)

```bash
grpcurl -plaintext localhost:9090 list

# SetStock, GetStock (unaires)
grpcurl -plaintext -d '{"product_id":50,"quantity":10}' localhost:9090 facturestock.stock.v1.StockService/SetStock
grpcurl -plaintext -d '{"product_id":50}' localhost:9090 facturestock.stock.v1.StockService/GetStock

# Produit inconnu -> NOT_FOUND
grpcurl -plaintext -d '{"product_id":99999}' localhost:9090 facturestock.stock.v1.StockService/GetStock

# ReserveStock (unaire) : 10 - 3 = 7
grpcurl -plaintext -d '{"reference":"demo","items":[{"product_id":50,"quantity":3}]}' localhost:9090 facturestock.stock.v1.StockService/ReserveStock

# Stock insuffisant -> FAILED_PRECONDITION
grpcurl -plaintext -d '{"items":[{"product_id":50,"quantity":100}]}' localhost:9090 facturestock.stock.v1.StockService/ReserveStock

# Liste vide -> INVALID_ARGUMENT
grpcurl -plaintext -d '{"items":[]}' localhost:9090 facturestock.stock.v1.StockService/ReserveStock

# ReleaseStock : restitue les quantités
grpcurl -plaintext -d '{"items":[{"product_id":50,"quantity":3}]}' localhost:9090 facturestock.stock.v1.StockService/ReleaseStock

# StreamStockLevels (streaming serveur) : un message par produit
grpcurl -plaintext -d '{"low_stock_only":false}' localhost:9090 facturestock.stock.v1.StockService/StreamStockLevels
```

## 3. SOAP (curl)

```bash
# ValidateTaxId : valide
curl -s -X POST http://localhost:8082/ws -H "Content-Type: text/xml; charset=utf-8" -d \
'<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:t="http://facturestock.com/tax/v1"><soapenv:Header/><soapenv:Body><t:ValidateTaxIdRequest><t:taxId>1234567A</t:taxId></t:ValidateTaxIdRequest></soapenv:Body></soapenv:Envelope>'

# ValidateTaxId : identifiant vide -> SOAP Fault (faultcode Client, INVALID_REQUEST)
curl -s -X POST http://localhost:8082/ws -H "Content-Type: text/xml; charset=utf-8" -d \
'<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:t="http://facturestock.com/tax/v1"><soapenv:Header/><soapenv:Body><t:ValidateTaxIdRequest><t:taxId></t:taxId></t:ValidateTaxIdRequest></soapenv:Body></soapenv:Envelope>'

# ComputeTax : 100 STANDARD + 50 REDUCED -> taxes 22.500, total 173.500
curl -s -X POST http://localhost:8082/ws -H "Content-Type: text/xml; charset=utf-8" -d \
'<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:t="http://facturestock.com/tax/v1"><soapenv:Header/><soapenv:Body><t:ComputeTaxRequest><t:line><t:description>Laptop</t:description><t:amount>100.000</t:amount><t:category>STANDARD</t:category></t:line><t:line><t:description>Book</t:description><t:amount>50.000</t:amount><t:category>REDUCED</t:category></t:line></t:ComputeTaxRequest></soapenv:Body></soapenv:Envelope>'

# ComputeTax : catégorie inconnue -> SOAP Fault UNKNOWN_TAX_CATEGORY
curl -s -X POST http://localhost:8082/ws -H "Content-Type: text/xml; charset=utf-8" -d \
'<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:t="http://facturestock.com/tax/v1"><soapenv:Header/><soapenv:Body><t:ComputeTaxRequest><t:line><t:amount>10.000</t:amount><t:category>XYZ</t:category></t:line></t:ComputeTaxRequest></soapenv:Body></soapenv:Envelope>'

# Le WSDL généré à partir de l'XSD
curl -s http://localhost:8082/ws/tax.wsdl
```

## 4. Résilience (pannes simulées)

```bash
# Panne du stock : 503 (après 3 essais), puis circuit breaker "stock" OPEN
docker compose stop stock-service
#   -> créer une facture : 503
curl -s http://localhost:8080/actuator/circuitbreakers
docker compose start stock-service
#   -> attendre ~30 s : de nouveau 201 ; le circuit repasse à CLOSED

# Panne de la taxe : la facture est créée quand même (mode dégradé, taux standard 19 %)
docker compose stop tax-service
#   -> créer une facture : 201
docker compose logs --tail 20 invoice-service      # ligne "DEGRADED MODE"
docker compose start tax-service
```