# Auditoria administrativa — 0.6.0

A migração Flyway V4 cria a tabela e os gatilhos de auditoria; não altera ou apaga cadastros existentes. Não há reconstrução retroativa. Os eventos começam quando a migração é aplicada. Registros incluem data/hora, ID, nome/login/perfil do autor no momento da ação, entidade e ID do alvo, ação e campos permitidos antes/depois.

São registrados cadastros e alterações de usuários, produtos, categorias e fornecedores; redefinições de senha (sem valor anterior/novo); ajustes de estoque (ID da movimentação). Entradas/saídas comuns continuam no histórico operacional. Apenas mudanças confirmadas por transação são persistidas; reenvios idempotentes não duplicam o ajuste. Atualizações sem alteração dos campos do catálogo são omitidas; alterações administrativas de usuários podem revogar sessão mesmo sem mudança de perfil. Os gatilhos usam contexto do ator definido pelo serviço na própria transação; ações diretas no banco sem contexto aparecem como sistema/sem ator, não são atribuídas a uma pessoa. Provisionamento inicial também aparece sem ator de aplicação.

A lista de campos registrados é explícita; não inclui senha, hash, token, cookie, versão de sessão ou corpo da requisição. Textos de nome/login e dados comerciais permitidos são registrados; não se deve inserir segredos nesses campos. Login/logout, tentativas falhas, exportações e consultas não compõem esta auditoria de alterações. Não é um sistema completo de monitoramento de segurança.

GET /api/admin/auditoria?entidade=PRODUTO&acao=ALTERAR&autor=admin&antesDe=0&limite=50. Todos os filtros opcionais; enumerações fixas, login exato, cursor por ID, limite 1–100. Apenas administrador, com sessão revalidada sob bloqueio compartilhado. A UI apresenta detalhes por campo alterado, sem HTML injetado. Não há rota de editar ou apagar auditoria; gatilho bloqueia UPDATE, DELETE e TRUNCATE. O proprietário do banco pode alterar/desabilitar gatilhos; portanto não é armazenamento imutável contra administração de infraestrutura. Na V6, o papel de execução tem somente leitura nesta tabela. O gatilho insere sob os privilégios do migrador. A política de retenção e os backups administrativos continuam a cargo da operação. Sem expurgo automático nesta versão.

Testes de integração cobrem acesso, campos permitidos, paginação, idempotência, falha de saldo e proteção contra remoção. Validação no navegador e estratégia de retenção ainda pendentes.

## Revisão 0.6.1

Refinamento exclusivamente visual: filtros responsivos, rótulos de ações diferenciados, nome do alvo quando consta dos snapshots, resumo das mudanças e comparação antes/depois. Identificadores permanecem disponíveis; quando não há nome histórico, mostra-se o ID, sem inventar ou consultar um nome atual. A contagem é da página exibida, não total global. Sem alteração na API, no banco ou nas permissões. Teste visual da revisão pendente.
