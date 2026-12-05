# Matriz de segurança — planejamento

Referência: checklist de 14 falhas fornecido para o projeto. Esta matriz é de aplicabilidade, não uma certificação ou auditoria concluída. As linhas abaixo descrevem controles e testes previstos; o status inicial não prova ausência de vulnerabilidades.

| Nº | Tema | Aplicabilidade | Controle e verificação |
|---|---|---|---|
| 1 | Administração sem autorização | Sim | Negar por padrão, testar 401/403 e papel no servidor. |
| 2 | IDOR | Sim | Estoque de organização única, perfis e campos permitidos; testar acesso a recursos e usuários por ID. |
| 3 | Chaves no cliente/API | Sim | Segredos só no servidor; inspecionar bundle e respostas. |
| 4 | Preços/totais manipuláveis | Adaptada | Calcular valor de estoque no servidor com decimal exato, limitar edição de custo. |
| 5 | Quantidade inválida | Sim | Validação no serviço e CHECK no banco; testar zero, negativos, limites e concorrência. |
| 6 | Pagamentos/webhooks | Não | Fora do escopo. |
| 7 | Cupons/bônus | Não | Fora do escopo; duplicação de movimentações é risco adicional tratado com idempotência. |
| 8 | Premium | Não | Fora do escopo. |
| 9 | Elevação de privilégio | Sim | DTOs específicos, mudança de papel administrativa, sem cadastro público. |
| 10 | Login por código | Adaptada | Login por senha com limitação por conta/IP, sessão expirada e revogável. |
| 11 | Injeção de prompt de IA | Não | Não existe integração de IA. |
| 12 | XSS | Sim | React com escape de texto, sem HTML arbitrário, CSP e testes de conteúdo. |
| 13 | Segredos no Git | Sim | .gitignore, varredura de todo histórico, rotacionar qualquer segredo real vazado. |
| 14 | Banco inseguro/SQL injection | Sim | PostgreSQL privado, consultas parametrizadas, privilégios mínimos; sem Supabase/Firebase/buckets/uploads. |

## Evidência na versão 0.2.0

- ConfiguracaoSeguranca.java: rotas administrativas limitadas a administrador, demais rotas negadas por padrão, CSRF ativo.
- UsuariosServico.java: consultas parametrizadas, hash BCrypt, verificação de papel e versão de sessão, bloqueio de alteração do próprio acesso, ausência de campos de senha nas respostas.
- LimiteLogin.java: limite por IP e conta em memória, por instância; não persistente.
- VerificarSessao.java: rejeição de sessão quando a conta é modificada ou desativada.
- V1__estrutura_inicial.sql e V2__versao_sessao.sql: restrições de dados e versão de sessão.
- AutenticacaoTest.java: casos de login/CSRF, logout, autorização, revogação, criação, redefinição de senha e limite por conta.
- FundacaoTest.java: saúde, bloqueio padrão e restrições PostgreSQL.

A presença desses controles não comprova ausência de falhas. Testes de estoque, auditoria administrativa persistente, interface, varredura de histórico, testes sob carga e infraestrutura estão pendentes. O limite de login reinicia com a instância e não é distribuído.

## Evidência adicional na versão 0.4.0

- EstoqueServico.java: autorização de mutações, filtragem de custos, parâmetros SQL, bloqueios PostgreSQL, idempotência e saldo transacional.
- EstoqueController.java: validação de DTOs, quantidades positivas, limites de campos e custos.
- AutenticacaoTest.java: teste de saídas concorrentes, reenvio, saldo insuficiente, quantidade zero e permissões.
- frontend/src/main.tsx: renderização React de texto, sem dangerouslySetInnerHTML; frontend/src/api.ts: chamadas de mesma origem, CSRF, sem armazenamento de credenciais no navegador.
- compose.yml: banco sem porta publicada, interface limitada a loopback; credenciais via ambiente.
- ConfiguracaoSeguranca.java: CSP para recursos locais, proibição de objetos e frames.

Build, auditoria npm e smoke test Docker configurados no CI. Verificar resultados no GitHub Actions; não há teste de navegador automatizado nesta fase. A exposição de segredos no histórico ainda exige varredura independente. JDBC substitui JPA no código de persistência atual.

## Prioridade futura

1. Autenticação, autorização, separação de campos e segredos.
2. Integridade transacional, concorrência, idempotência e validação das movimentações.
3. XSS, injeção SQL, limites de requisição, paginação e auditoria.
4. Análise de dependências, histórico Git e testes de regressão.

## Verificação externa

Antes de disponibilizar para terceiros: revisar GitHub (CodeQL, Dependabot, proteção de segredos, regras de branch e permissões de Actions), firewall, TLS, exposição de portas, privilégios do banco, backup/restauração e configuração de segredos. Não realizar testes em produção sem autorização.

## Revisão 0.5.0 — relatórios

Relatórios e CSV restritos no servidor a administrador e gestor, autorização revalidada no serviço, parâmetros SQL, período e paginação limitados, exportação limitada sem truncamento silencioso e neutralização de fórmulas em campos textuais. Testes de integração incluídos. Ainda não é auditoria final.

## Revisão 0.6.0 — auditoria

Auditoria administrativa transacional, autor obtido da sessão, campos permitidos e acesso exclusivo de administrador. Proteção contra alteração/remoção por SQL comum; não protege de proprietário do banco. Consultas parametrizadas e paginadas. Ver docs/auditoria.md para escopo e limitações. Auditoria final ainda pendente.

## Revisão de código 0.7.0 — validação pendente

Base: matriz acima e código 0.6.1, commit d5a5e8a8f2e3f4a18bb402f22fe8be0d1dc51f66. Não é certificação nem teste de invasão independente.

| Nº | Resultado da revisão e evidência a validar |
|---|---|
| 1 | Rotas administrativas e serviços restringem perfil, testes 401/403. |
| 2 | Organização única; acesso operacional compartilhado é intencional. Restrições por papel e campos, não isolamento multiempresa. |
| 3 | API não devolve hash ou credenciais; segredos via ambiente. Inspeção de bundle e histórico ainda necessária. Token CSRF é intencional, não segredo do servidor. |
| 4 | Custos decimais e totais calculados no servidor; teste de campo saldo indevido. |
| 5 | Validação de quantidade, bloqueio de linha, restrições SQL e idempotência; testes concorrentes existentes. |
| 6–8 | Pagamentos/webhooks, cupons/bônus e premium fora do escopo; idempotência de movimentos testada. |
| 9 | DTOs com rejeição de campos extras, autorização no servidor. Revalidar em testes; alinhar leituras protegidas com bloqueios de alterações administrativas em revisão posterior. |
| 10 | Login por senha; limites por IP/conta em memória, rejeição de senha maior que 72 bytes e de credenciais via URL. Sessão 30 min ociosa e até 8 horas após login. |
| 11 | IA fora do escopo. |
| 12 | Escape React, CSP, teste de texto armazenado; execução no navegador ainda deve ser verificada. |
| 13 | Gitleaks adicionado ao CI com imagem fixada por digest e redação de segredos. Resultado pendente. Apenas histórico alcançável pelos refs obtidos no checkout. |
| 14 | SQL parametrizado e teste de busca literal; banco privado. Privilégios do proprietário do banco não segregados nesta composição local. |

Controles adicionais: 64 KiB de corpo para mutações JSON (incluindo chunked), login formulário de tamanho conhecido até 16 KiB, restrição de formato, 600 solicitações de API/IP/minuto e até 32 simultâneas por instância, até 2 exportações simultâneas. Resposta 413/415/429/503 conforme caso, sem confiar em IP encaminhado pelo cliente. Limites locais e aproximados por janela fixa, não proteção completa contra DDoS; teste de carga e proxy confiável pendentes. Sem mudança de esquema. O login de sessões anteriores deve ser refeito.

Pendências: auditoria Java e imagem de container, lockfile npm versionado, testes manuais de autorização/CSRF/XSS, backup e restauração, revisão de infraestrutura, estratégia de retenção e separação de papéis do banco. Não expor publicamente antes de revisar esses pontos.

## v0.7.1 em desenvolvimento — autenticação

O filtro de login reserva a cota antes da verificação de senha e trata bloqueios por conta da mesma forma para todos os perfis. Os contadores em memória protegem uma instância por vez. O registro operacional da V5 guarda somente totais por minuto por 30 dias. A auditoria administrativa continua separada. A política completa, incluindo o risco de bloqueio intencional de administradores, a saturação, a retenção e o comportamento após reinício, está na [documentação de autenticação](autenticacao.md).
