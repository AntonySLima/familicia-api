# Plano: deploy do familicia-api na VPS via `subdominio`

## Objetivo
Publicar o `familicia-api` (Spring Boot 4 / Java 21 com o frontend React embutido) em **https://familicia.drakesh.tech**, usando o fluxo padrão do servidor: `sudo subdominio clonar` e depois `sudo subdominio subir`. O Postgres 16 roda no mesmo compose, sem porta exposta, e o banco começa vazio (o Flyway cria o schema pela `V1`).

```mermaid
flowchart LR
    U["Navegador"] -->|"HTTPS"| C["caddy (rate_limit + Let's Encrypt)"]
    C -->|"rede proxy, sub-familicia:8080"| W["familicia-web-1 (JRE 21, Spring Boot + SPA)"]
    W -->|"rede default do projeto"| D["familicia-db-1 (postgres:16-alpine)"]
    D --- V[("volume familicia_pgdata")]
```

## O que precisa da sua revisão

> [!IMPORTANT]
> **Divisão de tarefas:** o seu `sudo` pede senha e eu não consigo digitá-la. Eu faço as alterações no código, o commit e o push, e confiro o resultado por SSH sem sudo (curl, `ps`, logs do Caddy não são acessíveis). **Você** roda os comandos marcados com 🔑 (sudo) no servidor e me cola a saída quando algo der errado.

> [!WARNING]
> **Efeito no ambiente local:** o Docker Compose dá preferência a `compose.yml` em vez de `docker-compose.yml`. Depois desta mudança, um `docker compose up` na pasta local vai subir **a stack completa** (web + db), e não só o Postgres. Para subir só o banco local, use `docker compose -f docker-compose.yml up -d`. Alternativa: renomear o arquivo local para `docker-compose.dev.yml`. Me diga se prefere essa opção.

> [!NOTE]
> O commit vai incluir **apenas** os arquivos deste plano (`git commit -- <arquivos>`). As suas alterações já em stage (mover `plans/` para `docs/plans/`, `.dockerignore` etc.) continuam como estão, para você commitar quando quiser.

## Perguntas em aberto
- Nenhuma que bloqueie. Se o Asaas for ativado no futuro, a URL do webhook no painel do Asaas terá de apontar para `https://familicia.drakesh.tech/api/webhooks/...`.

---

## Mudanças propostas

### Repositório (`familicia-api`)

#### [NEW] compose.yml
Arquivo lido pelo `subdominio`. O serviço público se chama `web` e declara `expose: 8080`. Não há `container_name` nem `ports`, e os segredos vêm do `.env` do servidor.

```yaml
# Publicado em https://familicia.drakesh.tech por `sudo subdominio subir familicia`.
# Segredos ficam em /opt/subdominios/familicia/.env (nunca no git). Modelo: .envTemplate
# Desenvolvimento local (só o Postgres): docker compose -f docker-compose.yml up -d

services:
  web:
    build: .
    restart: unless-stopped
    expose: ["8080"]
    mem_limit: 768m
    env_file:
      - path: .env
        required: true
    environment:
      SPRING_PROFILES_ACTIVE: postgres
      POSTGRES_HOST: db
      POSTGRES_PORT: "5432"
      FAMILICIA_DEV_LOGIN_ENABLED: "false"
    depends_on:
      db:
        condition: service_healthy
    healthcheck:
      test: ["CMD-SHELL", "wget -qO- http://127.0.0.1:8080/api/public/health || exit 1"]
      interval: 30s
      timeout: 5s
      start_period: 90s
      retries: 3
    logging:
      driver: json-file
      options: { max-size: 10m, max-file: "3" }

  db:
    image: postgres:16-alpine
    restart: unless-stopped
    mem_limit: 256m
    environment:
      POSTGRES_DB: ${POSTGRES_DB:-familicia}
      POSTGRES_USER: ${POSTGRES_USER:-familicia}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?defina POSTGRES_PASSWORD no .env}
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${POSTGRES_USER:-familicia} -d ${POSTGRES_DB:-familicia}"]
      interval: 10s
      timeout: 5s
      retries: 5
    volumes:
      - pgdata:/var/lib/postgresql/data
    logging:
      driver: json-file
      options: { max-size: 10m, max-file: "3" }

volumes:
  pgdata:
```

Por que esta configuração:
- **768 MB para o web:** o `Dockerfile` já usa `MaxRAMPercentage=75`, o que dá cerca de 576 MB de heap. O servidor tem cerca de 6,8 GB livres.
- **`FAMILICIA_DEV_LOGIN_ENABLED` fixo em `false`:** garante que o login de desenvolvimento nunca fique ligado em produção, mesmo que alguém coloque `true` no `.env`.
- **Proxy reverso:** `server.forward-headers-strategy=framework` já existe, então o Spring confia no `X-Forwarded-Proto` enviado pelo Caddy (cookie `Secure`, redirect da Steam em HTTPS).

#### [MODIFY] .envTemplate
Acrescentar ao final um bloco comentado com os valores de produção na VPS, sem nenhum segredo:

```diff
+# ===================================================================
+# Produção na VPS (https://familicia.drakesh.tech) - /opt/subdominios/familicia/.env
+# POSTGRES_HOST/PORT e SPRING_PROFILES_ACTIVE são definidos pelo compose.yml
+# ===================================================================
+# FAMILICIA_STEAM_REALM=https://familicia.drakesh.tech
+# FAMILICIA_STEAM_CALLBACK_URL=https://familicia.drakesh.tech/api/auth/steam/callback
+# FAMILICIA_CORS_ALLOWED_ORIGINS=https://familicia.drakesh.tech
```

#### [MODIFY] Dockerfile
Só o comentário da linha 27 muda ("plano free do Render (512 MB)" passa a citar também o `mem_limit` de 768 MB da VPS). O comportamento é o mesmo.

#### [NEW] docs/plans/deploy-vps-subdominio.md
Cópia deste plano, versionada com o projeto.

---

### Servidor (`189.24.11.86`), executado por você 🔑

**Passo 1. Deploy key (o repositório é privado)**
```bash
sudo subdominio chave familicia
```
Copie a chave pública exibida e cadastre em GitHub → `AntonySLima/familicia-api` → *Settings → Deploy keys → Add deploy key*, **sem** "Allow write access".

**Passo 2. Clonar** (depois que eu fizer o push do `compose.yml`)
```bash
sudo subdominio clonar familicia git@github.com:AntonySLima/familicia-api.git
```

**Passo 3. Criar o `.env` de produção**
```bash
# gerar os segredos (rode 3 vezes, um valor para cada variável)
openssl rand -base64 48

sudo install -m 600 -o root -g root /dev/null /opt/subdominios/familicia/.env
sudo nano /opt/subdominios/familicia/.env
```
Conteúdo:
```dotenv
POSTGRES_DB=familicia
POSTGRES_USER=familicia
POSTGRES_PASSWORD=<openssl rand>
FAMILICIA_JWT_SECRET=<openssl rand>
FAMILICIA_CRYPTO_SECRET=<openssl rand>
FAMILICIA_JWT_EXPIRATION_HOURS=168
STEAM_API_KEY=<sua chave Steam Web API>
FAMILICIA_ADMIN_STEAM_ID=<seu SteamID64>
FAMILICIA_STEAM_REALM=https://familicia.drakesh.tech
FAMILICIA_STEAM_CALLBACK_URL=https://familicia.drakesh.tech/api/auth/steam/callback
FAMILICIA_FRONTEND_REDIRECT_URL=/login
FAMILICIA_CORS_ALLOWED_ORIGINS=https://familicia.drakesh.tech
FAMILICIA_MAX_ACTIVE_MEMBERS=6
ASAAS_ENABLED=false
```

> [!CAUTION]
> Guarde `FAMILICIA_CRYPTO_SECRET` no Passbolt (`pass.drakesh.tech`). Se ele for perdido ou trocado, os dados criptografados no banco (chaves Pix) ficam ilegíveis.

**Passo 4. Subir**
```bash
sudo subdominio subir familicia
```
O primeiro build roda no servidor (npm + Maven em 2 vCPU) e leva de 5 a 10 minutos. O `subdominio` gera o `/opt/caddy/sites/familicia.caddy`, recarrega o Caddy e pede o certificado.

**Atualizações futuras:** `sudo subdominio atualizar familicia` (faz `git pull` e rebuild).

---

## Plano de verificação

### Automatizada (local, antes do push)
```powershell
docker compose -f compose.yml config --quiet   # valida a sintaxe (com um .env de teste)
./mvnw -q test                                  # garante que o build não quebrou
```

### No servidor
| Verificação | Comando | Resultado esperado |
|---|---|---|
| Containers no ar | 🔑 `sudo subdominio listar` | `familicia: no ar (2 container(s))` |
| Logs do Spring/Flyway | 🔑 `sudo subdominio logs familicia 100` | `Successfully applied 1 migration` e `Started FamiliciaApiApplication` |
| Health via HTTPS | `curl -s https://familicia.drakesh.tech/api/public/health` (eu rodo) | `{"status":"UP"}` |
| SPA | `curl -sI https://familicia.drakesh.tech/` | `200` com cabeçalhos CSP |
| Banco não exposto | `ss -tlnp` (eu rodo) | sem porta 5432 ou 8080 no host |

### Manual (você)
1. Abrir https://familicia.drakesh.tech, clicar em **Entrar com Steam** e confirmar que volta logado para `/login` com o usuário criado.
2. Conferir no console admin que o seu SteamID aparece como administrador.

### Rollback
- `sudo subdominio descer familicia` tira o site do ar e mantém o volume e a pasta.
- Para voltar o código: `git revert` + push, depois `sudo subdominio atualizar familicia`.
- Nunca use `docker compose down -v`: isso apaga o banco.
