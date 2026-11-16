# Walkthrough — Console do Administrador (`/admin`) e Gerador de Orçamento em Imagem

## O que foi implementado

### 1. Console do Administrador Exclusivo (`/admin`)
- **Acesso Restrito ao Admin**:
  - Na barra de navegação ([Navbar.tsx](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/frontend/src/components/Navbar.tsx#L53-L65)), o botão **Console Admin** aparece exclusivamente para o membro logado com `role === 'ADMIN'`.
  - Na página [AdminConsolePage.tsx](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/frontend/src/pages/AdminConsolePage.tsx#L417-L441), caso um usuário comum tente acessar `/admin` diretamente pela URL, o acesso é bloqueado com uma tela de aviso.
- **Página da Família Limpa ([FamilyPage.tsx](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/frontend/src/pages/FamilyPage.tsx))**:
  - A página `/familia/:familyId` agora foca apenas na visualização dos integrantes da família e no compartilhamento do link da família, direcionando o administrador para o `/admin` através do botão **Abrir Console Admin**.

### 2. Funções Administrativas Concentradas no `/admin`
Na aba **Gerenciar Membros & Convites** do [AdminConsolePage.tsx](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/frontend/src/pages/AdminConsolePage.tsx#L679-L936):
- **Gestão dos Integrantes (`X/6 ativos`)**: ativar/desativar membros (`Power`), remover membros da família (`Trash2`) e visualizar quem já possui chave Pix cadastrada (`🔒 Pix cadastrado`).
- **Adição por Link do Perfil Steam ou SteamID64**: formulário rápido para adicionar qualquer conta Steam pelo link da comunidade ou ID numérico.
- **Links de Convite de Uso Único**: geração, cópia com 1 clique e exclusão de convites `/convite/:token`.
- **Importação Automática dos Amigos da Steam**: carrega a lista pública de amigos da conta Steam do administrador com busca em tempo real e botão `+ Adicionar`.

### 3. Simulador & Orçamento de Rateio com Geração de Imagem (`PNG`)
Na aba **Simulador & Orçamento em Imagem** do [AdminConsolePage.tsx](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/frontend/src/pages/AdminConsolePage.tsx#L939-L1159):
- **Busca de Jogos na Loja Steam + Adição Manual**: permite adicionar 1 ou vários jogos ao pacote de orçamento buscando diretamente no catálogo brasileiro da Steam (com capa e preço oficial) ou digitando manualmente.
- **Seleção de Participantes**: permite marcar/desmarcar quais membros ativos da família entram na simulação e calcula instantaneamente:
  - Valor Total do Pacote
  - Cota Individual por Participante (`R$ XX,XX / cada`)
  - Economia Individual (`R$ YY,YY` e `%` economizado em relação à compra individual)
  - Tabela comparativa automática de 2 a 6 pessoas
- **Gerador de Card em Imagem HD (HTML5 Canvas) + Proxy de Capa Steam**:
  - Endpoint [SteamController.java](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/src/main/java/br/com/familicia/controller/SteamController.java#L41-L49) (`GET /api/steam/game-cover`) e validação de segurança em [SteamApiService.java](file:///G:/Meu%20Drive/IdeaProjects/familicia-api/src/main/java/br/com/familicia/service/SteamApiService.java#L618-L645) garantem que as capas oficiais da Steam sejam desenhadas no `<canvas>` sem erro de CORS.
  - Botões para **Copiar Imagem (Ctrl+V direto no WhatsApp / Discord)**, **Baixar PNG**, **Compartilhar** (Web Share API) e **Publicar no Dashboard** (transformando o orçamento em sugestão aberta real).

---

## Validação e Testes Executados
- **Compilação Front-end (`build-frontend.ps1`)**: `tsc -b && vite build` concluído sem erros e bundle atualizado em `src/main/resources/static/`.
- **Testes Automatizados (`.\mvnw.cmd test`)**: 9 testes executados (`PixPayloadGeneratorTest`, `SteamApiServiceTest` e `FamiliciaIntegrationTest`), todos aprovados (`0 Failures, 0 Errors`).
