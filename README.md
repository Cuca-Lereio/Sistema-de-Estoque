<p align="center"><img src="frontend/public/assets/marca-estoque.svg" alt="Marca do Sistema de Estoque" width="88"></p>
<h1 align="center">Sistema de Controle de Estoque</h1>
<p align="center"><strong>Gestão de produtos, movimentações e relatórios com rastreabilidade e controle de acesso.</strong></p>
<p align="center">Projeto full-stack de portfólio · <strong>v0.7.1</strong> · interface em português · execução local</p>
<p align="center">
  <a href="https://github.com/Cuca-Lereio/Sistema-de-Estoque/actions/workflows/ci.yml"><img src="https://github.com/Cuca-Lereio/Sistema-de-Estoque/actions/workflows/ci.yml/badge.svg" alt="Integração contínua"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licen%C3%A7a-MIT-blue" alt="Licença MIT"></a>
</p>

## Visão geral

Aplicação web para o controle de estoque de **uma única organização**. Reúne cadastro de produtos, operações de entrada e saída, indicadores, relatórios e trilha de auditoria. O objetivo do projeto é demonstrar desenvolvimento full-stack com **integridade transacional, segurança por perfil, testes automatizados e implantação reproduzível com Docker**.

> **Estado do projeto:** a v0.7.1 foi validada em implantação **local**. A galeria mostra a interface reformulada em laboratório. A exposição à internet exige avaliação adicional.

## Galeria

Capturas reais da interface em execução, feitas em um laboratório local com dados sintéticos.

| Visão geral | Produtos |
| --- | --- |
| [![Painel com indicadores, gráficos e alertas](docs/imagens/capturas/visao-geral-v071.png)](docs/imagens/capturas/visao-geral-v071.png) | [![Catálogo de produtos com busca e filtros](docs/imagens/capturas/produtos-v071.png)](docs/imagens/capturas/produtos-v071.png) |

| Relatórios | Auditoria administrativa |
| --- | --- |
| [![Relatório com filtros, gráficos e exportações](docs/imagens/capturas/relatorios-v071.png)](docs/imagens/capturas/relatorios-v071.png) | [![Lista de registros e detalhe antes e depois](docs/imagens/capturas/auditoria-v071.png)](docs/imagens/capturas/auditoria-v071.png) |

### Referências visuais do projeto

Os [conceitos de interface](docs/imagens/portfolio/) orientaram a composição e a identidade visual da reformulação.

## Funcionalidades

- **Painel:** totais de produtos, unidades em estoque, alertas de estoque mínimo e visão financeira quando autorizada.
- **Cadastros:** categorias, fornecedores e produtos com SKU, custo unitário e estoque mínimo. O catálogo oferece busca, filtros e paginação.
- **Movimentações:** entradas, saídas e ajustes justificados, com saldo anterior e posterior e histórico consultável.
- **Integridade:** transações PostgreSQL, validações de saldo, proteção contra saídas concorrentes e idempotência por UUID para evitar duplicação por reenvio.
- **Relatórios:** filtros por período, produto e operação, gráficos de entradas e saídas, posição atual por categoria, itens críticos e exportação CSV/XLSX.
- **Usuários e acesso:** perfis Administrador, Gestor e Operador, com permissões conferidas no servidor.
- **Auditoria:** registro persistente de alterações administrativas, com consulta restrita a administradores e proteção por gatilhos no banco.

### Permissões por perfil

| Recurso | Administrador | Gestor | Operador |
| --- | :---: | :---: | :---: |
| Consultar produtos e saldos | ✅ | ✅ | ✅ |
| Registrar entradas e saídas | ✅ | ✅ | ✅ |
| Gerenciar produtos, categorias e fornecedores | ✅ | ✅ | — |
| Ajustar estoque com justificativa | ✅ | ✅ | — |
| Consultar custos e relatórios financeiros | ✅ | ✅ | — |
| Gerenciar usuários e consultar auditoria | ✅ | — | — |
| Excluir categorias sem vínculos | ✅ | — | — |

A exclusão preserva vínculos atuais e referências históricas de produtos registradas na auditoria. Para uma categoria vinculada, use a desativação. Os eventos de auditoria permanecem disponíveis.

O backend omite campos de custo em respostas destinadas ao Operador. A interface não é a única responsável pela autorização.

## Tecnologias

| Camada | Tecnologias |
| --- | --- |
| Frontend | React 19, TypeScript 5, Vite 7 |
| Backend | Java 25, Spring Boot 4.1.3, Spring Security |
| Persistência | PostgreSQL 18, JDBC / `JdbcTemplate`, SQL parametrizado |
| Migrações | Flyway (V1–V7) |
| Infraestrutura | Docker, Docker Compose, imagens multi-stage |
| Qualidade | JUnit, Maven, GitHub Actions, Gitleaks, `npm audit` |

A persistência utiliza **SQL explícito**, em vez de repositórios JPA, para controlar transações, bloqueios e consultas.

## Arquitetura

```mermaid
flowchart LR
    U["Navegador<br/>React + TypeScript"] -->|"HTTP local / mesma origem"| A["Spring Boot<br/>API REST + segurança + serviços"]
    A -->|"JDBC / SQL parametrizado"| B[("PostgreSQL 18")]
    M["Serviço de migração<br/>Flyway"] -->|"V1–V7"| B
```

O Docker Compose mantém o banco na rede do projeto, sem publicar a porta 5432. O perfil de implantação local validado usa uma rede Docker interna. A interface e a API são servidas pela aplicação Java em `127.0.0.1:8080`. Migrações e execução usam credenciais distintas.

## Executar localmente com Docker

**Pré-requisitos:** Docker Desktop ou Docker Engine com Compose v2, Git e acesso à internet na compilação inicial.

1. Clone o repositório:

   ```bash
   git clone https://github.com/Cuca-Lereio/Sistema-de-Estoque.git
   cd Sistema-de-Estoque
   ```

2. Crie um arquivo `.env` na raiz, substituindo **todos** os valores marcados por senhas fortes e diferentes:

   ```dotenv
   COMPOSE_PROJECT_NAME=estoque-portfolio
   ESTOQUE_DB_SENHA=SUBSTITUA_POR_SENHA_FORTE_1
   ESTOQUE_MIGRACAO_SENHA=SUBSTITUA_POR_SENHA_FORTE_2
   ESTOQUE_APP_SENHA=SUBSTITUA_POR_SENHA_FORTE_3
   ESTOQUE_ADMIN_LOGIN=administrador
   ESTOQUE_ADMIN_SENHA=SUBSTITUA_POR_SENHA_FORTE_4
   ESTOQUE_ADMIN_NOME=Administrador
   ```

   **Não use os valores ilustrativos acima como senhas.** A senha do administrador deve ter pelo menos 12 caracteres e no máximo 72 bytes UTF-8. Não existe conta ou senha padrão. O `.env` é ignorado pelo Git.

3. Inicie os serviços:

   ```bash
   docker compose up -d --build
   docker compose ps
   ```

4. Abra **http://127.0.0.1:8080** e entre com as credenciais de administrador definidas no `.env`.

5. Após a criação do administrador inicial, remova `ESTOQUE_ADMIN_LOGIN`, `ESTOQUE_ADMIN_SENHA` e, se desejar, `ESTOQUE_ADMIN_NOME` do arquivo de ambiente e recrie apenas o serviço HTTP:

   ```bash
   docker compose up -d --no-deps --force-recreate sistema
   ```

### Comandos úteis

```bash
docker compose ps                 # Estado dos serviços
docker compose logs --tail=100 sistema
docker compose down               # Para os serviços, preservando os volumes
```

**Atenção:** não use `docker compose down -v` se quiser conservar o banco. Para atualizar instalações existentes, siga [migração e reversão](docs/infraestrutura.md); a criação dos papéis é feita quando o volume do banco está vazio.

## Testes e qualidade

A esteira de CI possui quatro verificações: **backend**, **frontend**, **contêiner** e **segredos**. Na validação da v0.7.1 foram registrados **30 testes Maven aprovados**, build TypeScript/Vite, auditoria de dependências e verificação de segredos com Gitleaks.

Para verificar o frontend separadamente:

```bash
cd frontend
npm ci
npm run build
```

Os testes de integração do backend (`mvn verify` em `backend/`) exigem **um PostgreSQL descartável configurado e migrado**; a CI provisiona esse banco automaticamente. Não execute a suíte contra seu banco de uso.

## Segurança e limitações

- Sessão no servidor, BCrypt, proteção CSRF, revogação de sessões e limites progressivos de login.
- Separação entre os papéis de banco usados nas migrações e na aplicação.
- Banco sem porta publicada; serviço HTTP vinculado ao loopback.
- Auditoria administrativa protegida por gatilhos e permissões restritas.
- Limites de requisições e bloqueios de login são locais à instância e reiniciam com o processo.
- O projeto é **mono-organização** e não inclui pagamentos, importação de arquivos ou hospedagem pública.
- As análises de dependências e imagens documentam **riscos residuais**; testes aprovados não equivalem a certificação de segurança.

A v0.7.1 inclui a correção da CVE-2026-6653 por meio da `libxml2` corrigida do Debian Backports, com componentes PostgreSQL/libxslt recompilados para a ABI correspondente. Consulte os registros técnicos antes de reutilizar a imagem em outro perfil de implantação.

## Estrutura do repositório

```text
backend/          API, serviços, segurança, migrações e testes Java
frontend/         Interface React + TypeScript
infra/postgres/   Imagem PostgreSQL e preparação de papéis
docs/             Arquitetura, operações, segurança e procedimentos
.github/workflows/ci.yml
compose.yml       Ambiente integrado de execução local
Dockerfile        Build e distribuição da aplicação
```

## Documentação técnica

- [Arquitetura e requisitos](docs/arquitetura.md)
- [Operações de estoque](docs/estoque.md)
- [Relatórios e exportações](docs/relatorios.md)
- [Autenticação e administração](docs/autenticacao.md)
- [Auditoria administrativa](docs/auditoria.md)
- [Interface](docs/interface.md)
- [Infraestrutura, backup e reversão](docs/infraestrutura.md)
- [Avaliação de segurança das imagens PostgreSQL](docs/auditoria-imagem-postgres.md)
- [Correção da CVE-2026-6653](docs/correcao-cve-2026-6653.md)

## Evolução do projeto

A versão **v0.7.1** consolida autenticação, relatórios, auditoria, testes, separação de privilégios e implantação local documentada. O [PR de integração #29](https://github.com/Cuca-Lereio/Sistema-de-Estoque/pull/29) reúne as alterações de infraestrutura e a correção da biblioteca XML.

## Licença

Distribuído sob a [licença MIT](LICENSE).

<!-- Galeria: adicionar futuramente capturas reais do painel, relatórios e auditoria,
     com dados sintéticos e sem credenciais. Não usar imagens fictícias da aplicação. -->
