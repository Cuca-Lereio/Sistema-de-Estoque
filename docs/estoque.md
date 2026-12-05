# Operações de estoque (0.3.0)

API autenticada, categorias, fornecedores e produtos. Gestores e administradores criam e editam cadastros; operadores consultam e registram entradas/saídas. Ajustes exigem perfil de gestor/administrador e justificativa. Custos e valor agregado são omitidos para operadores. Não há exclusão física nem edição direta do saldo pela API. Produto com saldo diferente de zero não pode ser desativado.

GET /api/produtos, /api/categorias e /api/fornecedores: depoisDe (ID, padrão 0), limite 1–100; produtos também aceita busca (até 100 caracteres).
POST /api/produtos: sku, nome, categoriaId, fornecedorId opcional, custoUnitario, estoqueMinimo.
PUT /api/produtos/{id}: mesmos campos e ativo.
POST /api/categorias ou /api/fornecedores: nome. PUT /api/categorias/{id} ou /api/fornecedores/{id}: nome e ativo.
POST /api/movimentacoes: operacaoId (UUID gerado pelo cliente), produtoId, tipo, quantidade, justificativa. Reenvio idêntico pelo mesmo autor devolve o registro original; colisão de conteúdo/autor retorna 409.
GET /api/movimentacoes: antesDe (ID, padrão 0), limite 1–100, ordem decrescente. GET /api/painel: produtos ativos, unidades, alertas (saldo <= mínimo) e, para gestores, valor ao custo atual.

O backend usa JdbcTemplate com parâmetros e SQL explícito para transações e bloqueios PostgreSQL; a decisão substitui JPA na implementação de persistência atual. O bloqueio transacional por UUID precede o bloqueio da linha do produto. Saldo e registro da movimentação são confirmados juntos. Quantidades inteiras, sem fracionamento nesta fase.

Testes incluem reenvio idempotente, duas saídas concorrentes, saldo insuficiente, quantidade zero, restrições de perfil e ausência de custo na resposta de operador. Ainda faltam auditoria persistente administrativa, relatório CSV, validação de carga e auditoria de infraestrutura.
