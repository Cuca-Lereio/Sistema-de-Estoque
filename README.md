# Sistema de Controle de Estoque

<img src="frontend/public/assets/marca-estoque.svg" width="64" alt="Marca do Sistema de Estoque">

Projeto de portfólio para gestão de estoque com foco em integridade, segurança e rastreabilidade.

**Versão 0.7.1 — revisão de segurança em desenvolvimento.** Não é uma versão de produção.

## Recursos implementados

- Autenticação por sessão de servidor, perfis administrador/gestor/operador e gerenciamento de usuários.
- Categorias, fornecedores, produtos, saldo e estoque mínimo.
- Entradas, saídas, ajustes justificados e histórico de movimentações.
- Indicadores de estoque e valor ao custo atual (restrito a gestores e administradores).
- Relatórios de movimentações, filtros, gráfico diário, posição atual por categoria e estoque crítico, exportação CSV e Excel restrita a administradores e gestores.
- Auditoria administrativa persistente, restrita a administradores, com filtros e detalhes das alterações.
- Interface React em português, responsiva, integrada à API.
- Migrações Flyway, consultas parametrizadas e operações transacionais PostgreSQL.
- Limites de entrada e concorrência na API, duração máxima de sessão e varredura automatizada de segredos.
- Testes automatizados e compilação no GitHub Actions.

## Tecnologias

Java 25 LTS, Spring Boot 4.1.3, Spring Security, JdbcTemplate, PostgreSQL 18, Flyway, React, TypeScript, Vite, Maven, Docker Compose e JUnit. A persistência atual usa SQL explícito parametrizado, em vez de entidades JPA.

## Execução local com Docker

Para um banco novo, crie um arquivo local `.env` ignorado pelo Git. Use senhas fortes e distintas em `ESTOQUE_DB_SENHA` (provisionamento), `ESTOQUE_MIGRACAO_SENHA` (Flyway) e `ESTOQUE_APP_SENHA` (aplicação). Para criar o administrador inicial, defina `ESTOQUE_ADMIN_LOGIN` e `ESTOQUE_ADMIN_SENHA`. O nome pode ser definido em `ESTOQUE_ADMIN_NOME`. Consulte os [requisitos de senha](docs/autenticacao.md).

Para volumes de versões anteriores, siga primeiro o [procedimento de migração e reversão](docs/infraestrutura.md). O provisionamento de papéis ocorre somente na inicialização de um volume vazio.

```sh
docker compose up -d --build
```

Abra http://127.0.0.1:8080. A interface e a API compartilham origem. O banco não tem porta publicada. Depois de criar o administrador inicial, remova as duas variáveis de administrador do .env e recrie o serviço sistema; o volume de dados é preservado. Para parar: docker compose down (sem -v).

## Documentação

- [Arquitetura e requisitos](docs/arquitetura.md)
- [Matriz de segurança](docs/seguranca.md)
- [Autenticação e administração](docs/autenticacao.md)
- [Operações de estoque](docs/estoque.md)
- [Padrões de interface](docs/interface.md)
- [Relatórios](docs/relatorios.md)
- [Auditoria administrativa](docs/auditoria.md)

## Limitações

Interface inicial carrega até 1000 registros por catálogo; histórico tem paginação de 50 registros. Ainda faltam paginação completa de cadastros na UI, testes interativos de navegador, troca da própria senha e auditoria de produção. O limite de login é local à instância. Docker Compose é para desenvolvimento local; produção requer credenciais segregadas, TLS, menor privilégio, backups e revisão de infraestrutura. Não use dados reais antes dessas verificações.

Licença MIT.
