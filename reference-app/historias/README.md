# Histórias da aplicação de referência

As histórias são **fictícias** e seguem o formato de história do Jira da empresa:

- **Regras:** políticas que o fluxo deve seguir;
- **Critérios de aceite:** em Gherkin;
- **Definições técnicas.**

| Chave | Título | Componente principal |
|---|---|---|
| [PAG-100](PAG-100-criar-e-autorizar-consentimento.md) | Criar e autorizar consentimento de pagamento | consent-service |
| [PAG-101](PAG-101-iniciar-pagamento.md) | Iniciar pagamento com consentimento | payment-initiation-service |
| [PAG-102](PAG-102-processar-resultado-da-liquidacao.md) | Processar o resultado da liquidação | payment-status-processor |
| [PAG-103](PAG-103-cancelar-pagamento.md) | Cancelar pagamento pendente | payment-initiation-service |
| [PAG-104](PAG-104-consumir-consentimento-unico.md) | Marcar consentimento único como consumido | consent-service |
| [PAG-105](PAG-105-consultar-pagamentos-do-consentimento.md) | Consultar os pagamentos de um consentimento | payment-initiation-service |
