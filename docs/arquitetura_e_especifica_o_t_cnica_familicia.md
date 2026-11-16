# 🎮 Familicia — Especificação Técnica & Arquitetura

> **Resumo:** Aplicação web para gerenciar de forma colaborativa a sugestão e o rateio de jogos adquiridos na Família Steam (até 6 membros), automatizando a busca de jogos/amigos via Steam API, permitindo adesão dinâmica às sugestões (*"Tô dentro"*) e gerando cobranças individuais via **Pix Estático (BR Code)** em nome de quem assumir a compra do jogo.

---

## 1. Stack Tecnológica

### Back-end
* **Linguagem:** Java 21 (LTS)
* **Framework:** Spring Boot 4.x (`spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa`, `spring-boot-starter-security`, `spring-boot-starter-validation`)
* **Segurança & Autenticação:** Spring Security + JWT (autenticação via Steam OpenID 2.0 com Whitelist da Família)
* **Persistência:** Spring Data JPA / Hibernate
* **Banco de Dados:**
  * **Dev (padrão):** H2 persistido em arquivo local (`./data/familicia-db`)
  * **Produção / Docker:** PostgreSQL 16 (via `docker-compose.yml` com profile `postgres`)
* **Utilitários:** Lombok, Jackson, JJWT (`0.12.6`), `RestClient` (para chamadas à Steam Web API e Store API)

### Front-end (Escolha: React)
* **Framework:** React 19 + TypeScript + Vite
* **Estilização:** Tailwind CSS (com paleta *Dark Mode* inspirada na interface da Steam)
* **Gerenciamento de Estado / Requests:** TanStack Query (React Query) + Axios
* **Componentes Úteis:**
  * `qrcode.react` (renderização instantânea do QR Code Pix no navegador)
  * `lucide-react` (ícones)

---

## 2. Arquitetura, Fluxo Colaborativo e Integrações

### 2.1. Integração com a Steam & Whitelist da Família
Como a Valve não expõe o grupo familiar (`IFamilyGroupsService`) para aplicações de terceiros via OAuth/OpenID padrão, o fluxo é baseado em **Whitelist da Família (até 6 membros)**:

1. **Login via Steam OpenID 2.0 (Todos os Membros):**
   * Qualquer membro da família clica em *"Entrar com a Steam"*.
   * O Spring Boot redireciona para `https://steamcommunity.com/openid/login`.
   * No callback, o back-end valida a assinatura OpenID (`check_authentication`), extrai o `SteamID64` e verifica se ele está cadastrado e ativo na tabela `members` (ou se é o `SteamID64` do Admin inicial).
   * O back-end atualiza nome/avatar vindos da Steam e emite um token **JWT** contendo `memberId`, `steamId` e `role` (`ADMIN` ou `MEMBER`).
2. **Importação da Família pelo Admin:**
   * O Admin consulta `GET /api/steam/friends` (que usa `ISteamUser/GetFriendList/v1` e `ISteamUser/GetPlayerSummaries/v2`).
   * O Admin adiciona até **5 amigos** (totalizando no máximo **6 membros ativos** da Família Steam) na Whitelist via `POST /api/members`.
3. **Configuração Pix Individual:**
   * Qualquer membro logado pode cadastrar sua própria chave Pix (`pixKey`, `pixMerchantName`, `pixMerchantCity`) em `PUT /api/me/pix-config`, habilitando-se para assumir a compra de jogos em rateios.
4. **Busca Automática de Jogos (Store API):**
   * Ao sugerir um jogo, o membro digita o nome e o back-end consulta a API pública da loja brasileira (`https://store.steampowered.com/api/storesearch/?term={query}&l=portuguese&cc=BR`) para preencher:
     * Nome oficial do jogo
     * `appId`
     * Capa oficial (`https://cdn.akamai.steamstatic.com/steam/apps/{appId}/header.jpg`)
     * Preço atual na loja em Reais (BRL)

---

### 2.2. Ciclo de Vida do Rateio em 2 Etapas

1. **Etapa 1 — Sugestão Aberta (`OPEN`):**
   * Qualquer membro logado sugere um jogo (`POST /api/splits`).
   * Enquanto o rateio está `OPEN`, qualquer membro da família pode clicar em **"Tô dentro"** (`POST /api/splits/{id}/join`) ou **"Sair"** (`DELETE /api/splits/{id}/leave`).
   * A cada entrada ou saída (ou atualização de preço caso o jogo entre em promoção), o valor estimado por participante é recalculado dinamicamente (`total_amount / participantes`).
2. **Etapa 2 — Fechamento e Cobrança (`AWAITING_PAYMENT` -> `COMPLETED`):**
   * Quando o grupo decide comprar o jogo, aciona-se `POST /api/splits/{id}/close`, definindo quem será o **Comprador (`buyerId`)** e o valor final exato (`finalTotalAmount`).
   * O back-end valida que o comprador possui chave Pix configurada, calcula as cotas definitivas, marca a cota do próprio comprador como `PAID` automaticamente e gera os códigos **Pix Estático (BR Code)** para os demais participantes (`PENDING`).
   * Conforme o comprador (ou Admin) dá baixa nos pagamentos recebidos (`PATCH /api/splits/{splitId}/participants/{participantId}/status`), quando todos os participantes atingem `PAID`, o rateio muda automaticamente para `COMPLETED`.

---

### 2.3. Geração de Pix Estático (Padrão BR Code)
O código **Pix Copia e Cola** segue o padrão **EMVCo** do Banco Central do Brasil e é montado localmente no Spring Boot através de `PixPayloadGenerator` + `Crc16Util`.

#### Estrutura dos Campos EMV:
| ID | Descrição | Exemplo / Regra |
| :--- | :--- | :--- |
| `00` | Payload Format Indicator | `01` (Fixo) |
| `26` | Merchant Account Information | Template TLV: `0014br.gov.bcb.pix` + `01{tam}{chavePixDoComprador}` |
| `52` | Merchant Category Code | `0000` (Fixo) |
| `53` | Transaction Currency | `986` (BRL - Real) |
| `54` | Transaction Amount | Valor formatado com ponto (ex: `62.48`) |
| `58` | Country Code | `BR` |
| `59` | Merchant Name | Nome do comprador sem acentos (máx. 25 chars) |
| `60` | Merchant City | Cidade do comprador sem acentos (máx. 15 chars) |
| `62` | Additional Data Field (TxID) | Template TLV com subcampo `05`: `05{tam}{txIdAlfanumerico}` (máx. 25 chars) |
| `63` | CRC16 | Checksum `CRC16-CCITT (0xFFFF)` calculado sobre toda a string |

> **Regra de Arredondamento:** Ao dividir valores com dízimas (ex: `R$ 100,00 ÷ 3 = 33,333...`), o back-end arredonda cada cota para 2 casas decimais (`RoundingMode.HALF_UP`) e ajusta eventuais centavos de diferença na cota do comprador (`buyer`), garantindo que a soma das cotas bata exatamente com o valor total do jogo.

---

## 3. Modelagem do Banco de Dados

```text
+---------------------------+          +---------------------------+
|          members          |          |        game_splits        |
+---------------------------+          +---------------------------+
| id (PK, UUID)             |1        N| id (PK, UUID)             |
| steam_id (UNIQUE)         |----------| created_by_id (FK)        |
| persona_name              |1        N| buyer_id (FK, nullable)   |
| avatar_url                |----------| share_token (UNIQUE, UUID)|
| role (ADMIN | MEMBER)     |          | steam_app_id              |
| pix_key                   |          | game_title                |
| pix_merchant_name         |          | game_cover_url            |
| pix_merchant_city         |          | total_amount (DECIMAL)    |
| active (BOOLEAN)          |          | status (ENUM)             |
| created_at (TIMESTAMP)    |          | purchase_date (DATE)      |
+---------------------------+          | created_at (TIMESTAMP)    |
              |1                       +---------------------------+
              |                                      |1
              |N                                     |N
              |        +--------------------+        |
              +--------| split_participants |--------+
                       +--------------------+
                       | id (PK, UUID)      |
                       | game_split_id (FK) |
                       | member_id (FK)     |
                       | amount_owed        |
                       | pix_payload (TEXT) |
                       | tx_id (VARCHAR)    |
                       | status (ENUM)      |
                       | paid_at (TIMESTAMP)|
                       +--------------------+
```

---

## 4. Endpoints da API REST (Spring Boot)

### Autenticação & Perfil
* `GET  /api/auth/steam/login` — Inicia o redirecionamento OpenID 2.0 para a Steam.
* `GET  /api/auth/steam/callback` — Valida o retorno da Steam contra a Whitelist da Família e devolve o JWT.
* `POST /api/auth/dev-login` — *(Apenas em modo dev)* Gera token JWT para testes locais rápidos.
* `GET  /api/me` — Retorna dados do membro logado e suas configurações Pix.
* `PUT  /api/me/pix-config` — Atualiza chave Pix, nome do recebedor e cidade do membro logado.

### Steam Integration (Proxy)
* `GET  /api/steam/friends` — Busca lista de amigos da Steam do membro logado para importação.
* `GET  /api/steam/games?q={nome}` — Busca jogos na loja brasileira da Steam para auto-preencher título, capa e preço.

### Membros da Família
* `GET   /api/members` — Lista os membros cadastrados na família.
* `POST  /api/members` — *(Admin)* Adiciona/importa um membro na Whitelist da família (máx. 6 ativos).
* `PATCH /api/members/{id}/toggle` — *(Admin)* Ativa ou desativa um membro.

### Sugestões & Rateios (Splits)
* `GET    /api/splits` — Lista todos os rateios (filtros opcionais: `status`, `memberId`).
* `POST   /api/splits` — Cria uma nova sugestão de jogo (`OPEN`) e calcula as cotas estimadas iniciais.
* `GET    /api/splits/{id}` — Detalhes completos do rateio e status de cada participante.
* `PATCH  /api/splits/{id}` — Atualiza preço total ou dados da sugestão enquanto `OPEN`.
* `POST   /api/splits/{id}/join` — Membro logado adere à sugestão (`OPEN`) e recalcula cotas.
* `DELETE /api/splits/{id}/leave` — Membro logado sai da sugestão (`OPEN`) e recalcula cotas.
* `POST   /api/splits/{id}/close` — Fecha o rateio (`AWAITING_PAYMENT`), define o comprador (`buyerId`), trava as cotas e gera os códigos Pix.
* `PATCH  /api/splits/{splitId}/participants/{participantId}/status` — Alterna status entre `PAID` e `PENDING` (baixa manual pelo comprador ou Admin).
* `DELETE /api/splits/{id}` — Cancela ou remove um rateio.

### Rota Pública (Sem necessidade de login)
* `GET  /api/public/splits/{shareToken}` — Link compartilhável para WhatsApp/Discord onde cada membro visualiza o QR Code e o código *"Pix Copia e Cola"* da sua cota.
