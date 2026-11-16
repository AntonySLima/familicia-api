# Plano Técnico de Integração — Gateway de Pagamento Mercado Pago (OAuth + Pix Dinâmico + Baixa Automática)

## 1. Visão Geral da Arquitetura

O objetivo desta integração é permitir que **cada membro da Família Steam conecte sua própria conta do Mercado Pago** via **OAuth 2.0**, enquanto **você (dono da aplicação)** mantém apenas **um único aplicativo cadastrado no painel Mercado Pago Developers**.

Com esse modelo (**Mercado Pago Connect / OAuth**):
1. **Sem intermediação financeira (Risco Zero para o Dono do App)**: Quando um membro compra um jogo na Steam e fecha o rateio como comprador (`buyer`), a API do Familicia gera as cobranças Pix **em nome da conta Mercado Pago do próprio comprador** (usando o `access_token` OAuth dele).
2. **Dinheiro direto na conta de quem comprou o jogo**: Quando os outros membros da família pagam o QR Code Pix (de qualquer banco: Nubank, Itaú, Inter, BB, etc.), o valor cai **diretamente na conta Mercado Pago do membro comprador**, sem passar pela sua conta pessoal/empresarial.
3. **Baixa 100% Automática via Webhook**: Assim que o Pix é pago, o Mercado Pago notifica a API do Familicia (`POST /api/webhooks/mercadopago`), que consulta a veracidade do pagamento e altera automaticamente o status do participante para `PAID` (e o rateio para `COMPLETED` quando todos pagarem), eliminando a necessidade de envio de comprovantes e baixa manual.

```mermaid
sequenceDiagram
    autonumber
    actor Buyer as Membro Comprador (Buyer)
    actor Payer as Membro Participante (Pagador)
    participant App as Familicia API + Frontend
    participant MPAuth as Mercado Pago OAuth
    participant MPAPI as Mercado Pago Payments API

    rect rgb(25, 40, 56)
    Note over Buyer,MPAuth: Fase 1 — Conexão única da conta Mercado Pago (OAuth 2.0)
    Buyer->>App: Clica em "Conectar Mercado Pago"
    App-->>Buyer: Redireciona para auth.mercadopago.com.br/authorization
    Buyer->>MPAuth: Autoriza o app Familicia na conta MP dele
    MPAuth-->>App: Callback GET /api/mercadopago/oauth/callback?code=...&state=...
    App->>MPAPI: POST /oauth/token (troca code por access_token + refresh_token)
    MPAPI-->>App: Retorna access_token, refresh_token, mp_user_id
    App->>App: Criptografa tokens (AES-256-GCM) e salva no Member
    end

    rect rgb(35, 53, 32)
    Note over Buyer,MPAPI: Fase 2 — Fechamento do Rateio e Geração de Pix Dinâmico
    Buyer->>App: Fecha o rateio (POST /api/splits/{id}/close)
    loop Para cada participante (exceto o comprador)
        App->>MPAPI: POST /v1/payments (Bearer: buyer_access_token)<br/>payment_method_id="pix", amount=cota, external_reference=participantId
        MPAPI-->>App: Retorna mp_payment_id + qr_code (Pix Copia e Cola dinâmico)
        App->>App: Salva mp_payment_id e pix_payload no SplitParticipant
    end
    end

    rect rgb(42, 71, 94)
    Note over Payer,MPAPI: Fase 3 — Pagamento Pix e Baixa Automática (Webhook)
    Payer->>App: Abre o QR Code Pix no Familicia e paga pelo seu banco
    Payer->>MPAPI: Liquidação Pix no Banco Central / Mercado Pago
    MPAPI->>App: Webhook POST /api/webhooks/mercadopago (type=payment, data.id)
    App->>MPAPI: GET /v1/payments/{id} (Bearer: buyer_access_token)
    MPAPI-->>App: Confirma status == "approved"
    App->>App: Marca SplitParticipant como PAID e GameSplit como COMPLETED (se todos pagaram)
    end
```

---

## 2. O Que Você (Dono da Aplicação) Configura no Mercado Pago Developers

Você precisará criar apenas **1 aplicação** no painel [Mercado Pago Developers](https://www.mercadopago.com.br/developers/panel/app):

1. **Criar Aplicação**:
   - Nome: `Familicia Steam Split`
   - Produto: **Checkout Transparente / Pagamentos Online (API de Pagamentos + Marketplace/OAuth)**.
2. **Configurar Redirect URI (OAuth)**:
   - URL de redirecionamento OAuth em produção: `https://<seu-dominio-no-render>.onrender.com/api/mercadopago/oauth/callback`
   - URL local para testes: `http://localhost:8080/api/mercadopago/oauth/callback`
3. **Configurar Webhooks**:
   - URL de produção: `https://<seu-dominio-no-render>.onrender.com/api/webhooks/mercadopago`
   - Eventos selecionados: **Pagamentos (`payment`)** -> `payment.created` e `payment.updated`.
   - Copiar a **Assinatura Secreta (`Webhook Secret`)** gerada pelo Mercado Pago para validar a autenticidade das notificações (`x-signature`).
4. **Novas Variáveis de Ambiente no `.env` / `.envTemplate` / `render.yaml`**:
   ```dotenv
   MP_CLIENT_ID=seu_app_id_do_mercado_pago
   MP_CLIENT_SECRET=seu_client_secret_do_mercado_pago
   MP_REDIRECT_URI=http://localhost:8080/api/mercadopago/oauth/callback
   MP_WEBHOOK_SECRET=sua_assinatura_secreta_do_webhook
   MP_NOTIFICATION_BASE_URL=https://seu-app.onrender.com
   ```

> [!IMPORTANT]
> **Modo Coexistência (Mercado Pago + Chave Pix Manual)**:
> Recomenda-se manter o suporte híbrido: se o membro comprador tiver a conta do **Mercado Pago conectada**, o sistema gera o **Pix Dinâmico com baixa automática via Webhook**. Caso ele prefira usar apenas a **Chave Pix manual estática** (já existente hoje), o sistema continua gerando o BR Code EMVCo estático com baixa manual.

---

## 3. Alterações Propostas no Backend (Spring Boot)

### 3.1. Domínio e Banco de Dados (`domain/`)

#### [MODIFY] [Member.java](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/src/main/java/br/com/familicia/domain/Member.java)
Adicionar os campos para armazenar a conexão OAuth do Mercado Pago de forma criptografada com `CryptoUtil` (AES-256-GCM):
- `mpUserId` (`String`, `length = 64`): ID numérico da conta Mercado Pago do usuário.
- `mpPublicKey` (`String`, `length = 120`, opcional): Public Key retornada no OAuth.
- `encryptedMpAccessToken` (`String`, `length = 1000`): Access Token OAuth criptografado em AES-256-GCM.
- `encryptedMpRefreshToken` (`String`, `length = 1000`): Refresh Token OAuth criptografado em AES-256-GCM.
- `mpTokenExpiresAt` (`Instant`): Data/hora de expiração do `access_token` (renovado automaticamente via `refresh_token`).
- `mpConnectedAt` (`Instant`): Data/hora em que o membro vinculou a conta.
- Método utilitário `hasMercadoPagoConnected()` (`encryptedMpAccessToken != null && !encryptedMpAccessToken.isBlank()`) e `canReceivePayments()` (`hasMercadoPagoConnected() || hasPixConfigured()`).

#### [MODIFY] [SplitParticipant.java](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/src/main/java/br/com/familicia/domain/SplitParticipant.java)
Adicionar rastreamento do pagamento dinâmico criado no Mercado Pago:
- `mpPaymentId` (`Long` / `String`, indexado): ID da transação gerada em `POST /v1/payments` do Mercado Pago.
- `mpTicketUrl` (`String`, `length = 500`): Link externo de pagamento do Mercado Pago (caso o participante queira abrir direto na tela do Mercado Pago).
- `mpPaymentExpiresAt` (`Instant`): Data de expiração do QR Code dinâmico.

---

### 3.2. Serviços de Integração (`service/`)

#### [NEW] `MercadoPagoOAuthService.java`
Responsável pelo ciclo de vida OAuth 2.0 de cada membro da família:
- `buildAuthorizationUrl(AuthenticatedMember principal)`:
  - Gera um `state` assinado com HMAC (contendo `memberId` e timestamp de 10 minutos de validade para prevenção contra CSRF).
  - Retorna `https://auth.mercadopago.com.br/authorization?client_id=${MP_CLIENT_ID}&response_type=code&platform_id=mp&state=${state}&redirect_uri=${MP_REDIRECT_URI}`.
- `exchangeCodeForTokens(String code, String state)`:
  - Valida o `state` e identifica o `Member`.
  - Chama `POST https://api.mercadopago.com/oauth/token` com `client_id`, `client_secret`, `grant_type=authorization_code`, `code`, `redirect_uri`.
  - Criptografa `access_token` e `refresh_token` com `CryptoUtil.encrypt(...)` e salva no `Member`.
- `getValidAccessToken(Member buyer)`:
  - Verifica se `buyer.getMpTokenExpiresAt()` está próximo de expirar (ex: menos de 24h restantes).
  - Se estiver expirando, chama `POST https://api.mercadopago.com/oauth/token` com `grant_type=refresh_token`, atualiza os tokens criptografados no banco e retorna o `access_token` descriptografado pronto para uso.
- `disconnectMercadoPago(AuthenticatedMember principal)`:
  - Limpa os tokens OAuth do `Member` caso ele deseje desvincular sua conta.

#### [NEW] `MercadoPagoPaymentService.java`
Responsável pela criação de cobranças Pix dinâmicas e consulta de pagamentos:
- `createPixPaymentForParticipant(Member buyer, GameSplit split, SplitParticipant participant)`:
  - Obtém o `access_token` válido do `buyer` via `MercadoPagoOAuthService.getValidAccessToken(buyer)`.
  - Envia `POST https://api.mercadopago.com/v1/payments` com:
    - Header `Authorization: Bearer {buyerAccessToken}`
    - Header `X-Idempotency-Key: familicia-split-{split.id}-part-{participant.id}`
    - Body:
      ```json
      {
        "transaction_amount": 57.48,
        "description": "Familicia - Elden Ring (Cota de Joao)",
        "payment_method_id": "pix",
        "external_reference": "uuid-do-split-participant",
        "notification_url": "https://seu-app.onrender.com/api/webhooks/mercadopago?buyerId=uuid-do-buyer",
        "payer": {
          "email": "noreply@familicia.app",
          "first_name": "Joao"
        }
      }
      ```
  - Extrai da resposta:
    - `id` -> `participant.setMpPaymentId(...)`
    - `point_of_interaction.transaction_data.qr_code` -> `participant.setPixPayload(...)`
    - `point_of_interaction.transaction_data.ticket_url` -> `participant.setMpTicketUrl(...)`
- `processPaymentWebhook(String paymentId, UUID buyerId, String xSignature, String xRequestId)`:
  - Valida a assinatura `x-signature` enviada pelo Mercado Pago usando `MP_WEBHOOK_SECRET` (HMAC-SHA256 sobre `id:{data.id};request-id:{x-request-id};ts:{ts};`).
  - Busca os detalhes reais do pagamento em `GET https://api.mercadopago.com/v1/payments/{paymentId}` usando o `access_token` do comprador (`buyer`).
  - Se `status == "approved"`:
    - Localiza o `SplitParticipant` pelo `mpPaymentId` (ou `external_reference`).
    - Se ainda estiver `PENDING`, atualiza para `ParticipantStatus.PAID` e `paidAt = Instant.now()`.
    - Recalcula o status do `GameSplit`: se todos os participantes estiverem `PAID`, muda o status do rateio para `SplitStatus.COMPLETED`.

#### [MODIFY] [SplitService.java](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/src/main/java/br/com/familicia/service/SplitService.java)
No método `closeSplit(...)`:
- Verifica se o comprador (`buyer`) possui **Mercado Pago conectado (`buyer.hasMercadoPagoConnected()`)** ou **Chave Pix manual (`buyer.hasPixConfigured()`)**.
- Se tiver **Mercado Pago conectado**:
  - Chama `mercadoPagoPaymentService.createPixPaymentForParticipant(buyer, split, p)` para cada participante devedor, preenchendo o `pixPayload` com o QR Code dinâmico do Mercado Pago.
- Se não tiver Mercado Pago conectado, mas tiver **Chave Pix manual**:
  - Usa o gerador atual `pixPayloadGenerator.generatePayload(...)` como fallback.

---

### 3.3. Novos Endpoints e Segurança (`controller/` & `config/`)

#### [NEW] `MercadoPagoController.java`
- `GET /api/mercadopago/oauth/url` (Autenticado): Retorna a URL de autorização OAuth do Mercado Pago para o membro logado.
- `GET /api/mercadopago/oauth/callback` (Público - retorno do redirect do Mercado Pago): Recebe `code` e `state`, vincula a conta do membro e redireciona para o front-end (`/?mp=connected` ou `/?mp=error`).
- `DELETE /api/mercadopago/oauth/disconnect` (Autenticado): Desconecta a conta Mercado Pago do membro logado.

#### [NEW] `MercadoPagoWebhookController.java`
- `POST /api/webhooks/mercadopago` (Público, validado via HMAC `x-signature`):
  - Recebe as notificações de pagamento do Mercado Pago e dispara a confirmação automática de pagamento.
  - Também permite um endpoint `POST /api/splits/{splitId}/participants/{participantId}/sync-payment` para que qualquer usuário possa forçar uma checagem imediata do status no Mercado Pago caso queira atualizar na hora na tela.

#### [MODIFY] [SecurityConfig.java](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/src/main/java/br/com/familicia/config/SecurityConfig.java)
- Liberar (`permitAll()`) as rotas:
  - `/api/mercadopago/oauth/callback`
  - `/api/webhooks/mercadopago/**`

---

## 4. Alterações Propostas no Frontend (React + TypeScript)

#### [MODIFY] [PixConfigModal.tsx](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/frontend/src/components/PixConfigModal.tsx)
Transformar o modal **"Meu Pix"** em **"Recebimento Pix & Mercado Pago"** com duas opções claras:
1. **Conectar Conta Mercado Pago (Recomendado — Baixa Automática)**:
   - Botão **"Conectar com Mercado Pago"** que redireciona para o OAuth do Mercado Pago.
   - Mostra badge verde **"Conectado ao Mercado Pago (ID #...) • Baixa Automática Ativa"** quando conectado, com botão para desconectar.
2. **Chave Pix Manual (Fallback — Baixa Manual)**:
   - Mantém o formulário atual de CPF / Celular / E-mail / Chave Aleatória caso o usuário não queira usar o Mercado Pago.

#### [MODIFY] [PixPaymentModal.tsx](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/frontend/src/components/PixPaymentModal.tsx)
No modal de pagamento do QR Code Pix:
- Exibir o mesmo QR Code e botão "Copiar Pix Copia e Cola".
- Quando o rateio usar Pix Dinâmico do Mercado Pago:
  - Mostrar um aviso: *"⚡ Pagamento com confirmação automática via Mercado Pago — assim que você pagar, sua cota será marcada como PAGA automaticamente!"*
  - Fazer polling leve (ex: a cada 5 segundos enquanto o modal estiver aberto) ou botão **"Já paguei / Verificar pagamento"** para atualizar a tela em tempo real assim que o Pix for compensado.

---

## 5. Plano de Verificação e Testes

1. **Testes Automatizados (JUnit 5 + MockMvc)**:
   - Testar geração e validação do `state` OAuth e criptografia dos tokens (`access_token` e `refresh_token`) em `MercadoPagoOAuthServiceTest`.
   - Testar criação de cobrança Pix dinâmica mockando a API do Mercado Pago (`POST /v1/payments`) no fechamento do rateio (`closeSplit`).
   - Testar o recebimento do Webhook (`POST /api/webhooks/mercadopago`) com validação de assinatura HMAC-SHA256 e transição automática de `PENDING` -> `PAID` e `AWAITING_PAYMENT` -> `COMPLETED`.
2. **Teste Manual (Sandbox / Produção Mercado Pago)**:
   - Conectar uma conta pelo botão "Conectar Mercado Pago", fechar um rateio de R$ 1,00 e pagar o Pix para validar a baixa automática sem intervenção manual.
