# payment-initiation-service-api-test

Testes do `payment-initiation-service` no ambiente integrado (uat). Rodam no pipeline noturno de uat, contra os serviços implantados e o arranjo de pagamentos do ambiente.

```bash
mvn test
```

As URLs e a massa de uat vêm de variáveis do pipeline (`src/test/resources/uat.properties`). Nada roda localmente.

A ligação com o Zephyr Scale fica nos `groups` de cada teste (chave `PAG-T…`). A exportação dos casos está em [zephyr-casos.csv](zephyr-casos.csv).
