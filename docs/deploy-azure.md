# Deploying Inkfold to Azure

How to run Inkfold on Azure: the API on **App Service**, the database on **Azure Database for PostgreSQL**, scanned files in **Blob Storage** and the website on **Static Web Apps**. GitHub Actions deploys each push to `main`.

```
 Phone app ─┐                      ┌─► PostgreSQL Flexible Server (inkfold)
            ├─► api.yourdomain.com ─┤      (password from Key Vault)
 Website  ──┘   App Service (B1)    └─► Blob Storage: documents
 app.yourdomain.com                       (managed identity, no keys)
 Static Web Apps
```

Work through the parts in order. Part B (code changes) must be done before Part D.

---

## Part A: Prepare (one time)

- [ ] Create an **Azure** account (azure.microsoft.com/free) and turn on **MFA**.
- [ ] Create a **GitHub** account with 2FA and a **private** repository named `inkfold`.
- [ ] Install the tools:
  ```bash
  winget install Microsoft.AzureCLI
  winget install Git.Git
  ```
  Docker Desktop is optional, for testing the container locally.
- [ ] Sign in: `az login`
- [ ] Put the project in Git. First check that `.gitignore` leaves out `node_modules`, `dist`, `.angular`, `backend/target`, `backend/data`, `android/local.properties` and any keystores. Then:
  ```bash
  git init
  git add .
  git commit -m "Inkfold initial commit"
  git branch -M main
  git remote add origin https://github.com/<your-user>/inkfold.git
  git push -u origin main
  ```
- [ ] **Budget alert:** in the portal, open **Cost Management → Budgets**. Set $30 a month, with emails at 50%, 80% and 100%.
- [ ] Decide on the domain name, for example `inkfold.app`.
  - The website will be `app.<domain>`.
  - The API will be `api.<domain>`.

---

## Part B: Code changes before the first deploy ✅ done

All of these are in the repository. The `prod` profile (`backend/src/main/resources/application-prod.properties`) switches them on. The tests (`./mvnw verify`) include a run of the production profile against a real PostgreSQL 17.

**Before the first deploy, replace the placeholder domain `inkfold.app` with yours in three files:**
- `src/environments/environment.production.ts`
- `src/environments/environment.mobile-release.ts`
- `public/staticwebapp.config.json` (the `connect-src` entry)

| #   | Change | Why |
|-----|--------|-----|
| B1  | PostgreSQL driver plus `application-prod.properties`: SSL required, Hikari pool of about 10 connections | The app uses H2 locally |
| B2  | `DocumentStorage` backed by **Azure Blob**, using `DefaultAzureCredential` (managed identity). The local folder stays for development. | App Service's disk isn't kept between deploys |
| B3  | **Spring Session JDBC** | Web sign-ins survive restarts and deploys |
| B4  | `XSRF-TOKEN` cookie on `.<domain>` (`INKDAY_COOKIE_DOMAIN`) | Otherwise the website on `app.` can't send writes to `api.` |
| B5  | `server.forward-headers-strategy=framework` | The rate limiter sees each client's real IP address |
| B6  | Application Insights Java agent in the image | Errors, slow requests and logs |
| B7  | `backend/Dockerfile`: a Maven build on Java 25, then a JRE 25 runtime that runs as a non-root user | The image App Service runs |
| B8  | `environment.production.ts` with the API URL, plus `staticwebapp.config.json` (SPA fallback and security headers) | Deep links work; the site points at the real API |
| B9  | Production settings for the phone app (HTTPS API address) | Store builds |
| B10 | Email verification, password reset, delete account and data export (Account page; emails through Azure Communication Services) | Required by the stores and by privacy law |
| B11 | `.github/workflows/api.yml` (test, build the image, deploy), `web.yml` (build, upload the website) and `dependabot.yml` | Automatic deploys and dependency updates |

During development, emails are written to the API's log instead of being sent (`INKDAY_MAIL_TYPE=log`), so you can copy the links from there.

---

## Part C: Create the Azure resources

Run these in **Git Bash**. Write the generated names down. Storage account and registry names must be globally unique, lowercase, with no dashes.

```bash
RG=rg-inkfold-prod
LOC=centralindia                 # the region closest to your users; use it for everything
DB=inkfold-db-$RANDOM
ST=inkfoldfiles$RANDOM
ACR=inkfoldacr$RANDOM
KV=kv-inkfold-$RANDOM
PLAN=inkfold-plan
API=inkfold-api-$RANDOM
echo "DB=$DB ST=$ST ACR=$ACR KV=$KV API=$API"
az group create -n $RG -l $LOC
```

### C1. Database: PostgreSQL Flexible Server

```bash
az postgres flexible-server create -g $RG -n $DB -l $LOC \
  --tier Burstable --sku-name Standard_B1ms --storage-size 32 --version 17 \
  --admin-user inkfoldadmin --admin-password "<strong-password-24+chars>" \
  --public-access 0.0.0.0 --backup-retention 7
az postgres flexible-server db create -g $RG -s $DB -d inkfold
```

- `--public-access 0.0.0.0` allows connections from Azure services only.
- The free account covers B1ms with 32 GB for 12 months.

Next, create a separate app user. In the portal, open **Networking** and add your IP address temporarily. Connect with `psql` as `inkfoldadmin`, then run:

```sql
CREATE USER inkfold_app WITH PASSWORD '<another-strong-password>';
GRANT CONNECT ON DATABASE inkfold TO inkfold_app;
\c inkfold
GRANT CREATE, USAGE ON SCHEMA public TO inkfold_app;
```

Remove your IP rule afterwards. Flyway creates the tables the first time the API starts.

### C2. File storage: Blob Storage

```bash
az storage account create -g $RG -n $ST -l $LOC --sku Standard_LRS --kind StorageV2 \
  --min-tls-version TLS1_2 --https-only true \
  --allow-blob-public-access false --allow-shared-key-access false
az storage account blob-service-properties update -g $RG -n $ST \
  --enable-versioning true --enable-delete-retention true --delete-retention-days 14 \
  --enable-container-delete-retention true --container-delete-retention-days 14
ME=$(az ad signed-in-user show --query id -o tsv)
STID=$(az storage account show -g $RG -n $ST --query id -o tsv)
az role assignment create --assignee $ME --role "Storage Blob Data Contributor" --scope $STID
az storage container create --account-name $ST -n documents --auth-mode login
az storage container create --account-name $ST -n backups   --auth-mode login
```

Public access and account keys are both off, so the API reaches files through its managed identity only. Deleted or overwritten files can be recovered for 14 days.

### C3. Key Vault, container registry and Application Insights

```bash
az keyvault create -g $RG -n $KV -l $LOC --enable-rbac-authorization true
KVID=$(az keyvault show -n $KV --query id -o tsv)
az role assignment create --assignee $ME --role "Key Vault Secrets Officer" --scope $KVID
az keyvault secret set --vault-name $KV -n db-password --value "<inkfold_app password>"

az acr create -g $RG -n $ACR --sku Basic --admin-enabled false
ACRID=$(az acr show -n $ACR --query id -o tsv)

az extension add -n application-insights
az monitor app-insights component create -g $RG -a inkfold-insights -l $LOC --kind web
```

### C4. API hosting: App Service

```bash
az appservice plan create -g $RG -n $PLAN --is-linux --sku B1
az webapp create -g $RG -p $PLAN -n $API \
  --container-image-name mcr.microsoft.com/appsvc/staticsite:latest   # placeholder until the first deploy
az webapp identity assign -g $RG -n $API
PID=$(az webapp identity show -g $RG -n $API --query principalId -o tsv)

# What the API may touch, and nothing more
az role assignment create --assignee $PID --role "Storage Blob Data Contributor" --scope $STID
az role assignment create --assignee $PID --role "Key Vault Secrets User"       --scope $KVID
az role assignment create --assignee $PID --role "AcrPull"                      --scope $ACRID
az webapp config set -g $RG -n $API --generic-configurations '{"acrUseManagedIdentityCreds": true}'

# Hardening
az webapp update -g $RG -n $API --https-only true
az webapp config set -g $RG -n $API --always-on true --min-tls-version 1.2 \
  --ftps-state Disabled --http20-enabled true \
  --generic-configurations '{"healthCheckPath": "/actuator/health"}'
az webapp log config -g $RG -n $API --docker-container-logging filesystem
```

### C5. API settings

```bash
DBHOST=$(az postgres flexible-server show -g $RG -n $DB --query fullyQualifiedDomainName -o tsv)
AI=$(az monitor app-insights component show -g $RG -a inkfold-insights --query connectionString -o tsv)
az webapp config appsettings set -g $RG -n $API --settings \
  SPRING_PROFILES_ACTIVE=prod \
  WEBSITES_PORT=8080 \
  INKDAY_DB_URL="jdbc:postgresql://$DBHOST:5432/inkfold?sslmode=require" \
  INKDAY_DB_USER=inkfold_app \
  INKDAY_DB_PASSWORD="@Microsoft.KeyVault(VaultName=$KV;SecretName=db-password)" \
  INKDAY_STORAGE_TYPE=azure \
  INKDAY_BLOB_ENDPOINT="https://$ST.blob.core.windows.net" \
  INKDAY_BLOB_CONTAINER=documents \
  INKDAY_CORS_ORIGINS="https://app.yourdomain.com,https://localhost,capacitor://localhost" \
  INKDAY_SECURE_COOKIES=true \
  INKDAY_COOKIE_DOMAIN=yourdomain.com \
  INKDAY_PUBLIC_API_URL="https://api.yourdomain.com" \
  INKDAY_WEB_URL="https://app.yourdomain.com" \
  INKDAY_MAIL_ENDPOINT="https://<communication-services-name>.<region>.communication.azure.com" \
  INKDAY_MAIL_FROM="no-reply@yourdomain.com" \
  APPLICATIONINSIGHTS_CONNECTION_STRING="$AI"
```

- The `INKDAY_*` names are internal setting names; users never see them.
- `INKDAY_PUBLIC_API_URL` is used in share links. `INKDAY_WEB_URL` is used in password-reset and confirmation emails.
- The `prod` profile already uses `X-Forwarded-For` for the client address, Secure cookies, Blob storage and Azure email.
- The mail settings come from step C7.

### C6. Website: Static Web Apps

```bash
az staticwebapp create -g $RG -n inkfold-web -l eastasia --sku Free
az staticwebapp secrets list -g $RG -n inkfold-web --query properties.apiKey -o tsv
```

- Save the printed deployment token as the GitHub secret `AZURE_STATIC_WEB_APPS_API_TOKEN`. The repository's own `web.yml` workflow builds and uploads the site, so don't let Azure add a second workflow.
- Static Web Apps only offers a few regions (`eastasia` is used here), but the site is served worldwide.
- `public/staticwebapp.config.json` sends every page address to `index.html` and adds the security headers (CSP, HSTS and others).

### C7. Email: Azure Communication Services

Needed for password-reset and email-confirmation emails.

1. In the portal, create an **Email Communication Service** (`inkfold-email`). Under **Provision domains**, add **your custom domain**.
2. Add the TXT (domain verification), SPF and DKIM records it shows to your DNS (Part E). Wait until all three show **Verified**.
3. Create a **Communication Service** (`inkfold-mail`, data location: your region's geography).
4. Open **Email → Domains** and connect the verified domain.
5. Let the API send without a key. Assign its managed identity a role on the Communication Service:
   ```bash
   ACS=$(az communication show -g $RG -n inkfold-mail --query id -o tsv)
   az role assignment create --assignee $PID --role "Contributor" --scope $ACS
   ```
   For tighter access, use a custom role with only `Microsoft.Communication/CommunicationServices/Read`, `.../Write` and `Microsoft.Communication/EmailServices/write`.
6. Put the Communication Service endpoint and `no-reply@yourdomain.com` in `INKDAY_MAIL_ENDPOINT` and `INKDAY_MAIL_FROM` (step C5).

Cost: well under $1 a month for account emails (charged per email sent).

---

## Part D: Deploy the API with GitHub Actions (no stored passwords)

1. Create an identity GitHub can sign in as (OIDC):
   ```bash
   APPID=$(az ad app create --display-name gh-inkfold-deploy --query appId -o tsv)
   az ad sp create --id $APPID
   az ad app federated-credential create --id $APPID --parameters '{"name":"main","issuer":"https://token.actions.githubusercontent.com","subject":"repo:<your-user>/inkfold:ref:refs/heads/main","audiences":["api://AzureADTokenExchange"]}'
   az role assignment create --assignee $APPID --role "AcrPush" --scope $ACRID
   az role assignment create --assignee $APPID --role "Website Contributor" \
     --scope $(az webapp show -g $RG -n $API --query id -o tsv)
   ```
2. In GitHub, open **Settings → Secrets and variables → Actions**.
   - **Secrets:**
     - `AZURE_CLIENT_ID` (the `$APPID` value)
     - `AZURE_TENANT_ID` (`az account show --query tenantId -o tsv`)
     - `AZURE_SUBSCRIPTION_ID`
     - `AZURE_STATIC_WEB_APPS_API_TOKEN` (from C6)
   - **Variables:** `ACR_NAME`, `API_APP_NAME`, `RESOURCE_GROUP`.
   - Create an environment named `production` under **Settings → Environments**. You can require your own approval before each deploy there.
3. The `api.yml` workflow runs on every push and pull request that touches `backend/`:
   - `./mvnw verify` (all tests, including PostgreSQL)
   - On `main` only, after the tests pass:
     - `azure/login` (OIDC)
     - `az acr build` (the image, tagged with the commit)
     - `az webapp config container set`
     - A wait until `/actuator/health` answers `UP`
   - The deploy job is skipped until the `API_APP_NAME` variable exists, so pushes before Azure is set up just run the tests.
4. The `web.yml` workflow builds the website on every change and uploads it to Static Web Apps from `main`.
5. Push to `main`, then check `https://<api-name>.azurewebsites.net/actuator/health`. It should return `{"status":"UP"}`.

---

## Part E: Domain and HTTPS

1. Buy the domain, through App Service Domains or any registrar. Create a DNS zone:
   ```bash
   az network dns zone create -g $RG -n yourdomain.com
   ```
   At the registrar, set the domain's name servers to the four Azure name servers the zone lists.
2. **API:** add these DNS records:
   - CNAME: `api` → `<api-name>.azurewebsites.net`
   - TXT: `asuid.api`, with the verification ID Azure shows

   Then:
   ```bash
   az webapp config hostname add -g $RG --webapp-name $API --hostname api.yourdomain.com
   az webapp config ssl create -g $RG -n $API --hostname api.yourdomain.com
   az webapp config ssl bind -g $RG -n $API --certificate-thumbprint <thumbprint> --ssl-type SNI
   ```
3. **Website:** add a CNAME record `app` pointing at the Static Web App's default host name. Then:
   ```bash
   az staticwebapp hostname set -n inkfold-web -g $RG --hostname app.yourdomain.com
   ```
4. **Smoke test:**
   - Sign up on `https://app.yourdomain.com`.
   - Add a to-do and a contact.
   - Scan a document.
   - Create a share link and open it in a private window.

---

## Part F: Phone app

1. Build a release and copy it into the Android project. This uses `environment.mobile-release.ts` (your HTTPS API) and switches plain HTTP off:
   ```bash
   npm run cap:android:release
   ```
2. In Android Studio, use **Build → Generate Signed App Bundle**.
   - Create the **upload key** and keep it outside the project, with a backup.
   - Losing it means you can't publish updates.
3. Install the build on your own phone and use it daily.
4. iOS needs a Mac: Xcode, an Apple Developer account and TestFlight.

---

## Part G: Security and operations checklist

**Security**
- [ ] MFA on Azure, GitHub, the domain registrar and email.
- [ ] PostgreSQL: Azure services only; temporary IP rules removed.
- [ ] Storage: public access off, account keys off, managed identity only.
- [ ] No secrets in Git. Everything sensitive is in Key Vault or GitHub Secrets.
- [ ] App Service: HTTPS only, TLS 1.2, FTP off, Always On, health check set.
- [ ] Defender for Cloud (free tier): High recommendations fixed.
- [ ] Dependabot on for Maven, npm, Docker and GitHub Actions.

**Monitoring and recovery**
- [ ] Alerts:
  - HTTP 5xx above 5 in 5 minutes
  - Health check failing
  - Database CPU above 80%
  - Database storage above 80%
- [ ] Availability test on `https://api.yourdomain.com/actuator/health`.
- [ ] Backups: the server's automatic backups give point-in-time restore for 7 days (raise to 35 with `--backup-retention 35`). For longer-term copies, add the server to an **Azure Backup vault** (PostgreSQL Flexible Server long-term retention).
- [ ] One test restore: **PostgreSQL → Restore** to a new server, check it, then delete that server.

---

## Part H: Before publishing to the stores

| Upgrade | How | About |
|---|---|---|
| 2 API instances (deploys without downtime) | `az appservice plan update -g $RG -n $PLAN --number-of-workers 2`, or move to P0v3 for slots | +$13–45 a month |
| Bigger database | `az postgres flexible-server update -g $RG -n $DB --sku-name Standard_B2s` | +$15–35 a month |
| High availability | General Purpose tier with `--high-availability ZoneRedundant` | about doubles the database cost |
| Static Web Apps Standard | Portal → Hosting plan | +$9 a month |
| Privacy policy, terms and a support email | Pages on the website | — |
| Store accounts | Google Play ($25 once), Apple ($99 a year) | — |

---

## Monthly cost (estimates, check the Azure pricing calculator)

| | First 12 months | After that |
|---|---|---|
| App Service B1 | about $13 | about $13 |
| PostgreSQL B1ms + 32 GB | $0 | about $16 |
| Container Registry Basic | about $5 | about $5 |
| Blob, Key Vault, Insights, DNS, domain | about $2–3 | about $2–3 |
| **Total** | **about $20** | **about $36** |
| At store launch (Part H) | | **about $60–130** |
