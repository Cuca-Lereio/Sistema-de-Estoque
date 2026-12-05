# Autenticação e administração — 0.2.0

## Inicialização local

Use as variáveis de banco descritas no README. Para o primeiro início com banco vazio, forneça ESTOQUE_ADMIN_LOGIN e ESTOQUE_ADMIN_SENHA por meio seguro, e opcionalmente ESTOQUE_ADMIN_NOME. Não há credenciais padrão. Após provisionar, retire essas variáveis do ambiente e reinicie. O provisionamento não altera contas se a tabela já tiver registros. Não registre credenciais no terminal compartilhado, no Git ou em logs.

Login entre 3 e 80 caracteres ASCII (letras, números, ponto, sublinhado, hífen). Senha de pelo menos 12 caracteres e no máximo 72 bytes em UTF-8 (limite BCrypt). Hash BCrypt custo 12. A senha nunca é devolvida pela API.

## Contrato da API

- GET /api/autenticacao/csrf: token e nome do cabeçalho.
- POST /api/autenticacao/login: formulário URL-encoded username/password; cabeçalho CSRF obrigatório; 204 ou 401/403/429.
- GET /api/autenticacao/eu: ID, login e perfil da sessão.
- POST /api/autenticacao/sair: CSRF obrigatório; 204.
- GET /api/admin/usuarios?depoisDe=0&limite=50: paginação por ID, limite 100.
- POST /api/admin/usuarios: JSON login, nome, senha, perfil.
- PATCH /api/admin/usuarios/{id}: JSON perfil, ativo; revoga sessões da conta.
- PUT /api/admin/usuarios/{id}/senha: JSON senha; revoga sessões da conta.

Perfis: ADMINISTRADOR, GESTOR e OPERADOR. Todas as rotas administrativas verificam papel no servidor. Não há cadastro público. Administrador não pode alterar o próprio papel, estado ou senha através das rotas administrativas. Alterações administrativas concorrentes são serializadas e revalidam o autor dentro da transação.

O cliente deve preservar o cookie de sessão, pedir token antes do login e renovar o token após login/logout. Para alterações, enviar o cabeçalho devolvido pelo endpoint. Não salvar senha nem cookie em localStorage.

## Proteções e limites

Sessão expira após 30 minutos de inatividade, ID renovado no login, cookie HttpOnly e SameSite Strict. ESTOQUE_COOKIE_SEGURO=true e HTTPS são obrigatórios fora de desenvolvimento HTTP no loopback. Sessões revogadas são rejeitadas na requisição seguinte mediante consulta de versão/estado/perfil no banco. Logout invalida a sessão atual.

Limite em memória por instância: 60 tentativas/IP/minuto e 10 tentativas/conta/5 minutos, incluindo sucessos. As tabelas de limite têm capacidade máxima; quando cheias rejeitam novos identificadores até expiração. Não confia em cabeçalhos de IP do cliente. Reinício zera limites; produção com múltiplas instâncias precisa de armazenamento compartilhado e configuração confiável de proxy. Não há recuperação de senha pública, MFA, troca da própria senha ou auditoria administrativa persistente nesta versão; serão tratadas antes de uso real.

Testes automatizados utilizam contas fictícias em PostgreSQL descartável. Segurança de infraestrutura, limites sob carga, histórico completo do Git e testes de navegador seguem pendentes.
