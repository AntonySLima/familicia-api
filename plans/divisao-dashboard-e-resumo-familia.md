# Plano — Divisão de "Jogos & Rateios" e "Resumo da Família" + Bloqueio por Pagamento Pendente

## Decisões Alinhadas
1. **Navegação Principal (`Navbar.tsx`)**:
   - **Jogos & Rateios** (`/`)
   - **Resumo da Família** (`/resumo`)
   - **Família** (`/familia/:familyId`)
   - **Console Admin** (`/admin`, exclusivo para `ADMIN`)
2. **Página "Jogos & Rateios" (`/`, `DashboardPage.tsx`)**:
   - Topo enxuto com o botão **Sugerir Jogo** e alerta em destaque caso o usuário tenha algum Pix pendente.
   - Mantém apenas o que está em andamento: abas **Sugestões Abertas (`OPEN`)** e **Cobranças Pix (`AWAITING_PAYMENT`)**.
   - **Regra de Inadimplência**: se o usuário logado tiver qualquer pagamento Pix pendente (`PENDING` em rateio `AWAITING_PAYMENT`), ele **não pode sugerir novos jogos** e **não pode clicar em "Tô Dentro!"** para entrar em novos rateios (validado no front-end e no back-end em `SplitService.java`). No Simulador do Console Admin (`/admin`), a simulação permanece livre para todos os membros.
3. **Nova Página "Resumo da Família" (`/resumo`, `FamilySummaryPage.tsx`)**:
   - **Economia Total da Família & Economia Individual**: quanto a família inteira e o usuário logado deixaram de gastar comprando juntos em vez de comprarem sozinhos pelo preço cheio.
   - **Meus Saldos Pessoais & Total Gasto**: cards de **A Receber (Meus Rateios)**, **O Que Eu Devo (Pix)** e **Total Gasto pela Família**.
   - **Biblioteca / Histórico de Jogos Concluídos (`COMPLETED`)**: listagem completa dos jogos já quitados pela família.
