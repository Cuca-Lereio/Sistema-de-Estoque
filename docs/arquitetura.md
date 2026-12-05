# Arquitetura e requisitos

## Escopo inicial

Aplicação para uma única organização, com estoque compartilhado (não multiempresa). Não inclui loja virtual, pagamentos, cupons, assinaturas, IA ou upload de arquivos. Essas decisões são provisórias e devem ser revisitadas se o escopo mudar.

## Perfis previstos

| Operação | Administrador | Gestor | Operador |
|---|---|---|---|
| Consultar produtos, saldo e alertas | Sim | Sim | Sim |
| Consultar custos e relatórios financeiros | Sim | Sim | Não |
| Cadastrar/alterar produtos, categorias e fornecedores | Sim | Sim | Não |
| Registrar entrada e saída | Sim | Sim | Sim |
| Ajustar saldo com justificativa | Sim | Sim | Não |
| Gerenciar usuários e papéis | Sim | Não | Não |
| Consultar auditoria administrativa | Sim | Não | Não |

A API deve impor essas regras e filtrar campos de custo; esconder botões não é autorização. Identificadores de usuário, papel, saldo e totais não serão aceitos como campos controláveis pelo cliente em operações comuns.

## Camadas

React + TypeScript → API REST → Spring Security → serviços transacionais → repositórios JPA → PostgreSQL. A interface e a API deverão compartilhar origem na distribuição local, evitando CORS aberto. Flyway controla mudanças de esquema; Hibernate não cria ou atualiza tabelas automaticamente.

## Modelo de dados

- usuários: login único, hash de senha, perfil, estado ativo.
- categorias e fornecedores: cadastro e estado ativo.
- produtos: SKU único, nome, categoria, fornecedor opcional, custo decimal, saldo inteiro e estoque mínimo.
- movimentações: produto, autor, tipo, quantidade, saldo anterior/posterior, justificativa e instante.

O estoque inicial é zero. Entradas e saídas usam quantidade positiva; ajuste é expresso pelo tipo e diferença positiva, sempre justificado. Saldo nunca fica negativo. A movimentação futura deve bloquear a linha do produto durante a transação, validar o saldo, calcular valores no servidor, registrar histórico e confirmar tudo atomicamente. Erros não podem gravar alterações parciais. A operação deve aceitar identificador de idempotência para prevenir duplicação por reenvio.

## Segurança e execução

Sessão de servidor com cookie HttpOnly, SameSite e Secure sob HTTPS, CSRF ativo e revogação no logout/desativação; login por senha com hash adaptativo e limitação de tentativas. Não haverá cadastro público. Provisionamento inicial de administrador exigirá mecanismo explícito sem senha padrão. Esses recursos ainda serão implementados.

Na execução local, API ligada ao loopback; banco sem porta pública. Produção exigirá HTTPS, credenciais próprias, privilégios mínimos, segregação de migração, backup e restauração testada. Logs sem senhas, tokens ou dados desnecessários.

## Entregas

0.1.0: fundação e testes iniciais.
0.2.x: autenticação, autorização, cadastro de usuários e produtos.
0.3.x: movimentações, concorrência e relatórios.
0.4.x: interface React, integração e experiência de uso.
1.0.0: auditoria, testes manuais, documentação operacional e publicação.
