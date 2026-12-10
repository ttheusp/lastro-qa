# Redis: divergências do embedded em relação ao real

| Tema | Testcontainers (`redis:<versão>`) | codemonstur embedded-redis 1.5.0 | Impacto |
|---|---|---|---|
| Versão no Windows | A da imagem | **Redis 5.0.14 apenas** (binário antigo) | Comandos e opções de versões 6+ (ex.: algumas opções de `SET`, ACL) podem faltar |
| Linux e macOS | A da imagem | Binários que exigem **OpenSSL 3** em runtime | Falha ao subir se a máquina não tiver OpenSSL 3 |
| Indisponibilidade simulada | Parar o container ou usar Toxiproxy | Parar o servidor embedded | Falha de rede só com Docker |

Recomendação: se o uso de Redis for só cache simples, o embedded atende. Para lock, scripts Lua ou comandos novos, o teste só roda com Docker: sem ele, é pulado com aviso visível (`@Testcontainers(disabledWithoutDocker = true)` ou o equivalente do suporte do projeto).
