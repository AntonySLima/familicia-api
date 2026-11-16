# Plano de Implementação — Console do Administrador (`/admin`) e Gerador de Orçamento em Imagem

## Objetivo
Criar um **Console de Administração (`/admin`)** exclusivo para o administrador da Família Steam (`role === 'ADMIN'`), centralizando todas as operações administrativas da família (adicionar/remover/ativar/desativar membros e convites) e incluindo uma ferramenta de **Simulação e Orçamento de Rateio** capaz de gerar uma **imagem (PNG)** pronta para compartilhar em grupos de WhatsApp, Discord ou Telegram.

---

## Mudanças Propostas

```mermaid
flowchart LR
    Navbar["Navbar (Botão Console Admin)"] -->|Apenas ADMIN| AdminPage["AdminConsolePage (/admin)"]
    FamilyPage["FamilyPage (/familia/:id)"] -->|Somente leitura + Atalho Admin| AdminPage
    AdminPage --> TabMembers["Aba 1: Gestão de Membros & Convites"]
    AdminPage --> TabSimulator["Aba 2: Simulador & Orçamento em Imagem"]
    TabSimulator --> SteamSearch["Busca Loja Steam + Proxy de Capa"]
    TabSimulator --> CanvasGen["Gerador de Card PNG (Canvas HD)"]
    CanvasGen --> ShareActions["Copiar Imagem (Ctrl+V) / Baixar PNG / Compartilhar"]
```

### 1. Back-end (Roteamento SPA e Proxy de Capa da Steam para o Canvas)

Para que a imagem PNG gerada pelo navegador inclua a **capa oficial do jogo na Steam** sem bloqueio de CORS (`Tainted Canvas`), adicionaremos um endpoint seguro no `SteamController` que busca a imagem apenas de domínios oficiais da Steam (`steamstatic.com` / `akamaihd.net`) e a retorna com cabeçalhos apropriados, além de registrar a rota `/admin` no `SpaForwardController`.

#### [MODIFY] [SpaForwardController.java](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/src/main/java/br/com/familicia/controller/SpaForwardController.java)
- Adicionar `"/admin"` na lista de rotas encaminhadas para `forward:/index.html`.

#### [MODIFY] [SteamController.java](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/src/main/java/br/com/familicia/controller/SteamController.java)
- Adicionar endpoint `GET /api/steam/game-cover?url=...` que valida se o host pertence ao CDN oficial da Steam (`steamstatic.com`, `akamaihd.net`, `steampowered.com`) e retorna os bytes da imagem (`image/jpeg` / `image/png`) para uso livre no `<canvas>` gerador do orçamento.

---

### 2. Front-end — Navegação, Proteção de Rota e Limpeza da Página da Família

#### [MODIFY] [Navbar.tsx](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/frontend/src/components/Navbar.tsx)
- Adicionar link de navegação **"Console Admin"** (`/admin`) com ícone `Shield`, renderizado exclusivamente quando `member.role === 'ADMIN'`.

#### [MODIFY] [App.tsx](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/frontend/src/App.tsx)
- Registrar a rota protegida `/admin` apontando para `AdminConsolePage`.

#### [MODIFY] [FamilyPage.tsx](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/frontend/src/pages/FamilyPage.tsx)
- Remover os controles de administração direta (botões de ativar/desativar, excluir membro e painel de importação de amigos da Steam), mantendo a página limpa apenas para visualização dos integrantes da família.
- Exibir, para o usuário `ADMIN`, um botão de atalho **"Gerenciar no Console Admin"** que leva para `/admin`.

---

### 3. Front-end — Novo Console do Administrador (`AdminConsolePage.tsx`)

#### [NEW] [AdminConsolePage.tsx](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/frontend/src/pages/AdminConsolePage.tsx)
- **Guarda de Permissão (`role === 'ADMIN'`)**:
  - Caso um membro sem permissão de administrador acesse `/admin`, exibe tela de bloqueio com botão para voltar ao Dashboard.
- **Seção 1 — Administração de Membros da Família**:
  - **Integrantes Atuais (`X/6 ativos`)**: cards com ações para **Ativar/Desativar** (`Power`), **Remover da Família** (`Trash2`), status de cadastro do Pix (`🔒 Pix cadastrado` / `⚠️ Sem chave Pix`) e botão para copiar o link da família.
  - **Adicionar Membros**:
    - Importação automática da lista **Meus Amigos da Steam** com filtro de pesquisa em tempo real e botão `+ Adicionar`.
    - Formulário rápido para adicionar membro por **Link do Perfil Steam ou SteamID64** (`memberApi.addMemberByProfile`).
    - Gerador e lista de **Convites de Uso Único** (`inviteApi.createInvite`, copiar link `/convite/:token` e excluir convite).
- **Seção 2 — Simulador e Gerador de Orçamento de Rateio (com Exportação de Imagem)**:
  - **Seleção de Jogo(s) / Valores**:
    - Busca integrada na Loja Steam (`steamApi.searchGames`) para preencher automaticamente nome, capa e preço atual, ou edição manual do título, preço cheio, preço no orçamento/promoção e observação opcional (ex.: *"Promoção de Inverno Steam"*).
    - Possibilidade de adicionar **1 ou mais jogos** no mesmo orçamento (ex.: simular um pacote de jogos para a família).
  - **Seleção de Participantes da Simulação**:
    - Checkboxes com os membros ativos da família (para simular quem vai entrar no rateio) + opção rápida de simular por quantidade de pessoas (2 a 6 participantes).
  - **Resumo Financeiro e Tabela Comparativa**:
    - Valor total do orçamento, valor da cota por participante selecionado, economia individual em relação à compra individual e comparativo automático de valores caso entrem 2, 3, 4, 5 ou 6 membros.
  - **Gerador de Imagem para Grupos (HTML5 Canvas HD)**:
    - Preview ao vivo do **Card de Orçamento Familicia** (com capa dos jogos, valores, lista de participantes simulados, tabela de cotas por número de pessoas e rodapé da família).
    - Botão **"Copiar Imagem (WhatsApp / Discord)"**: copia o PNG diretamente para a área de transferência (`ClipboardItem`) para colar com `Ctrl+V` no grupo.
    - Botão **"Baixar Imagem (.PNG)"**: faz o download do arquivo `orcamento-familicia.png`.
    - Botão **"Compartilhar"** (Web Share API quando suportado pelo navegador/celular).
    - Botão **"Criar Sugestão Real no Dashboard"**: permite transformar o jogo simulado em uma sugestão aberta (`OPEN`) real caso o admin queira oficializar o rateio.

---

## Plano de Verificação

### Testes Automatizados
- Executar o build completo do front-end TypeScript + Vite e a suíte de testes de integração do Spring Boot:
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\build-frontend.ps1
  .\mvnw.cmd test
  ```
- Adicionar teste em `FamiliciaIntegrationTest` validando o acesso às rotas administrativas e ao endpoint de capa da Steam.

### Verificação Manual
1. Logar como `ADMIN` e verificar o botão **Console Admin** na barra de navegação.
2. Acessar `/familia/:familyId` e confirmar que a listagem está limpa (apenas leitura) e que todas as ações de adicionar/remover membros foram movidas para `/admin`.
3. Em `/admin`, testar a aba de **Simulação & Orçamento**, buscar um jogo da Steam, selecionar membros participantes e clicar em **Copiar Imagem** e **Baixar Imagem PNG** para validar o card gerado.
