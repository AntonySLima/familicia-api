# Plano — Tema Preto e Branco Minimalista + Alternância Modo Escuro / Modo Claro

## Decisões Alinhadas
1. **Estética Preto e Branco (Estilo Vercel / Shadcn UI)**:
   - Substituir as cores azuis/verdes da Steam na interface por uma paleta **Preto, Branco e Tons de Cinza (`Zinc`)** de alto contraste.
   - Manter cores semânticas discretas apenas nos indicadores de status (`PAGO` em verde, `PENDENTE` em âmbar, `Erro` em vermelho).
2. **Modo Escuro (Padrão) e Modo Claro com Ícone Sol/Lua**:
   - Criar `ThemeContext` (`dark` por padrão, persistido em `localStorage` na chave `familicia_theme`).
   - Adicionar botão com ícone **Sol / Lua** (`Sun` / `Moon`) na `Navbar` e também no topo das páginas públicas (`LoginPage`, `PublicSplitPage`, `InvitePage`).
3. **Gerador de Imagem do Orçamento (`AdminConsolePage.tsx`)**:
   - O card PNG gerado no `<canvas>` segue automaticamente o tema atual selecionado:
     - **Modo Escuro**: fundo preto (`#09090b` / `#18181b`), destaques em branco puro e cinza, mantendo badge discreta de economia.
     - **Modo Claro**: fundo branco/gelo (`#ffffff` / `#f4f4f5`), textos e destaques em preto (`#09090b`) e bordas suaves.
