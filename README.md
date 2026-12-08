# Controle Financeiro

App Android gratuito para controlar gastos, Pix e o que sobra no mês para guardar.

## Baixar

Abra **Releases** (à direita, ou em `/releases/latest`) no celular e baixe **ControleFinanceiro.apk**.
Ao instalar, permita "instalar apps desta fonte". Na primeira abertura, informe sua renda, gastos fixos e teto do cartão.

## O que ele faz

- **Captura automática** pelos avisos do banco: compras no cartão, Pix enviados e recebidos.
  Lê notificações de Nubank, Itaú, Inter, BB, Caixa, Santander, C6, PicPay, Mercado Pago, PagBank, Bradesco,
  Samsung Wallet e Google Wallet, e o SMS do Bradesco Cartões. Uma mesma compra vinda de dois lugares entra uma vez só.
  A leitura dos outros bancos é aproximada: avisos com formato diferente podem não ser reconhecidos.
- **Sobra do mês**: renda (ou salário lançado) − gastos fixos − gastos variáveis − saída Pix.
- **Mês da fatura**: o mês segue o fechamento do cartão, ajustável mês a mês.
- **Cofrinhos**: investimentos, reserva de emergência, viagem e os que você criar, com saldo e meta.
- **Fechamento do mês** com gráficos, comparação com o mês anterior e os maiores gastos.
- **Importação de PDF** da fatura (fechada ou em aberto) e do extrato do **Bradesco**, com as parcelas futuras.
- Categorias editáveis que aprendem com você, teto do cartão, planilha .csv do mês.

Os dados ficam só no celular. O app não tem servidor e não envia nada para lugar nenhum.

## Para quem for mexer no código

Cada envio para `main` gera uma versão pelo GitHub Actions. A assinatura usa o segredo `KEYSTORE_B64`
(keystore em base64) configurado no repositório.
