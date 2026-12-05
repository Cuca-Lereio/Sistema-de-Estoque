# Sistema de Controle de Estoque

Projeto de portfólio para gestão de estoque, com foco em integridade dos dados, segurança e rastreabilidade.

**Estado atual: 0.2.0 — autenticação e administração em desenvolvimento.** Ainda não há interface nem operações de estoque disponíveis. Não é uma versão de produção.

## Tecnologias

- Java 25 LTS, Spring Boot 4.1.3, Spring Security e Maven.
- PostgreSQL 18, Flyway e Spring Data JPA.
- React, TypeScript e Vite (planejados).
- Docker Compose (planejado para execução local).
- JUnit e GitHub Actions.

## Documentação

- [Arquitetura e requisitos](docs/arquitetura.md)
- [Matriz de segurança](docs/seguranca.md)
- [Autenticação e administração](docs/autenticacao.md)

## Estado da implementação

A API oferece saúde, autenticação por sessão e gerenciamento administrativo de usuários; outras rotas são negadas por padrão. A fundação possui migrações e testes de integração. O banco não deve ser exposto à internet. Credenciais são fornecidas pelo ambiente, não pelo código.

## Execução de desenvolvimento

Requer Java 25, Maven 3.9+ e PostgreSQL 18 disponível. Crie um banco de desenvolvimento exclusivo e forneça as variáveis ESTOQUE_DB_URL, ESTOQUE_DB_USUARIO e ESTOQUE_DB_SENHA por meio seguro. Exemplo de URL local (sem credenciais): jdbc:postgresql://localhost:5432/estoque.

Na pasta backend, execute:

```sh
mvn verify
mvn spring-boot:run
```

Para criar o primeiro administrador, siga [o guia de autenticação](docs/autenticacao.md). A aplicação escuta em 127.0.0.1:8080 por padrão. A rota GET /api/saude devolve somente o estado básico da aplicação. Os testes exigem banco descartável; não os execute em banco de produção. O GitHub Actions usa um PostgreSQL temporário.

Licença MIT. Dados reais e segredos não devem ser publicados.
