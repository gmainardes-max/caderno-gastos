# Controle Financeiro

App Android pessoal que registra sozinho os gastos a partir dos avisos do Bradesco:

- **Compras no cartão**: lidas do SMS/RCS do Bradesco Cartões ("COMPRA APROVADA NO CARTAO FINAL ...").
- **Pix**: lidos da notificação do app Bradesco. Pix recebido entra como entrada.
- **Compras antigas**: importadas dos SMS que já estão no celular.
- Categoria automática pela loja; quando você corrige uma loja, o app aprende.
- Orçamento do mês, resumo por categoria e planilha (.csv) do mês.

Os dados ficam só no celular.

## Como instalar

1. Abra a página de **Releases** deste repositório no celular (logado no GitHub) e baixe `ControleFinanceiro.apk` da versão mais recente.
2. Toque no arquivo e permita "instalar apps desta fonte" quando o Android pedir.
3. Abra o app e siga o quadro verde: **Permitir** a leitura de notificações e **Importar** os SMS.
4. Se aparecer "Configuração restrita": Configurações › Apps › Controle Financeiro › ⋮ › **Permitir configurações restritas**, e tente de novo.

Cada envio para a branch `main` gera uma nova versão automaticamente (GitHub Actions). As novas versões instalam por cima, sem perder os dados.
