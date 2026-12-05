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

## Prioridade futura

1. Autenticação, autorização, separação de campos e segredos.
2. Integridade transacional, concorrência, idempotência e validação das movimentações.
3. XSS, injeção SQL, limites de requisição, paginação e auditoria.
4. Análise de dependências, histórico Git e testes de regressão.

## Verificação externa

Antes de disponibilizar para terceiros: revisar GitHub (CodeQL, Dependabot, proteção de segredos, regras de branch e permissões de Actions), firewall, TLS, exposição de portas, privilégios do banco, backup/restauração e configuração de segredos. Não realizar testes em produção sem autorização.
