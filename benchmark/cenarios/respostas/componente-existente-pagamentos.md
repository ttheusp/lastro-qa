# Respostas do desenvolvedor às dúvidas do diagnóstico

Respondido por Dev Exemplo (time de pagamentos) em 10/12/2026. Respondi o que eu sei; o resto fica com vocês.

- **Moeda:** sim, só aceitamos BRL. Qualquer outra moeda é recusada com 422, e isso é intencional.
- **Valor igual ao limite do consentimento:** o pagamento **deve ser aceito**. A regra é "o pagamento não pode exceder o limite"; igual ao limite não excede. Se o serviço recusa 1000,00 com limite 1000,00, está errado.
- **Mesma chave de idempotência com outro corpo:** não sei qual é a regra. Esse teste foi desligado antes de eu entrar no time. Pergunte ao PO.
