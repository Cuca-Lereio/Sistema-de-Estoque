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

## Evidência inicial

A configuração de segurança nega todas as rotas exceto GET /api/saude, sem login padrão. A migração impõe restrições de saldo, quantidade, custo, perfil e referências. Os testes de integração verificam a saúde, o bloqueio de rotas e algumas restrições do PostgreSQL. Autenticação, autorização granular, integridade transacional e interface ainda não existem e não podem ser avaliadas.

## Prioridade futura

1. Autenticação, autorização, separação de campos e segredos.
2. Integridade transacional, concorrência, idempotência e validação das movimentações.
3. XSS, injeção SQL, limites de requisição, paginação e auditoria.
4. Análise de dependências, histórico Git e testes de regressão.

## Verificação externa

Antes de disponibilizar para terceiros: revisar GitHub (CodeQL, Dependabot, proteção de segredos, regras de branch e permissões de Actions), firewall, TLS, exposição de portas, privilégios do banco, backup/restauração e configuração de segredos. Não realizar testes em produção sem autorização.
