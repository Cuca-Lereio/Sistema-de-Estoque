# Autenticação e administração

## Inicialização local

Use as variáveis de banco descritas no README. Para o primeiro início com banco vazio, forneça ESTOQUE_ADMIN_LOGIN e ESTOQUE_ADMIN_SENHA por meio seguro, e opcionalmente ESTOQUE_ADMIN_NOME. Não há credenciais padrão. Após provisionar, retire essas variáveis do ambiente e reinicie. O provisionamento não altera contas se a tabela já tiver registros. Não registre credenciais no terminal compartilhado, no Git ou em logs.

Login entre 3 e 80 caracteres ASCII (letras, números, ponto, sublinhado, hífen). Senha de pelo menos 12 caracteres e no máximo 72 bytes em UTF-8 (limite BCrypt). Hash BCrypt custo 12. A senha nunca é devolvida pela API.

## Contrato da API

- GET /api/autenticacao/csrf: token e nome do cabeçalho.
- `POST /api/autenticacao/login` aceita formulário URL-encoded com proteção CSRF. Os retornos de autenticação são 204, 401, 403, 429 e 503.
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

## Limites de login da v0.7.1 (etapa A)

Cada processo admite 20 pedidos por IP em 1 minuto e 5 por login normalizado em 5 minutos. As janelas são fixas a partir da primeira admissão e usam relógio monotônico. Todo pedido que chega ao filtro de login consome a cota disponível de IP, inclusive quando a conta está bloqueada. Uma tentativa admitida consome a cota da conta, inclusive em caso de sucesso ou indisponibilidade posterior. O filtro usa o endereço da conexão e ignora cabeçalhos de encaminhamento fornecidos pelo cliente. Entradas com formato de login inválido compartilham uma única chave.

Cinco recusas de credencial em até cinco minutos, contados da primeira recusa admitida no episódio, iniciam um bloqueio de cinco minutos. O segundo episódio inicia dez minutos e os seguintes, quinze. O histórico de progressão vale uma hora desde o primeiro bloqueio. Cada sucesso limpa o histórico e as falhas consecutivas. Os prazos das cotas e qualquer bloqueio já iniciado continuam até a expiração. Um pedido recusado por limite nunca renova o bloqueio. O HTTP 429 informa em `Retry-After` o maior prazo aplicável de conta e IP, arredondado para cima em segundos. Uma indisponibilidade do autenticador retorna 503 e não acrescenta uma falha de credencial.

Admissão e atualização de estado são atômicas por instância. O BCrypt roda fora da seção sincronizada. Até cinco resultados pendentes por conta são aplicados na ordem de admissão. Isso preserva a ordem entre sucessos e falhas mesmo que as verificações terminem fora de ordem. Se uma verificação atravessar a janela e a fila estiver cheia, a aplicação responde 503 com indicação de nova tentativa. Cada tabela tem teto de 10 mil chaves. Ao atingir o teto, a aplicação preserva as proteções em curso e recusa novas chaves com 503 até a limpeza. A varredura de expiração ocorre no máximo uma vez por minuto. Continuam valendo os limites de corpo, simultaneidade e frequência da API, além de CSRF.

**Disponibilidade de contas legítimas.** Alguém que conhece um login pode impedir temporariamente novos acessos a essa conta, inclusive se for administrativa. Depois de cada expiração, uma nova sequência de falhas pode repetir o bloqueio. A cota de IP pode atingir vários usuários sob o mesmo NAT. O teto de quinze minutos, a ausência de renovação por pedidos já bloqueados e a preservação de sessões válidas limitam o impacto. O operador deve respeitar a espera indicada. Não há privilégios especiais de login nem indicação pública de qual cota foi atingida. A mensagem de erro é igual para credencial inválida, conta ausente ou inativa. Para contas ausentes e inativas o provedor segue o caminho de comparação com hash fictício. Os contadores dependem da atividade recente, e latências de rede ou do banco podem variar.

**Reinicialização.** Reiniciar o processo descarta bloqueios, cotas e resultados em andamento. Cada réplica aplicaria sua própria cota. O desenho se destina à implantação local com uma instância. A política de sessão continua sujeita a expiração e revogação independentes.

**Eventos.** A migração aditiva V5 cria `eventos_login`. Há quatro totais por minuto de gravação, relativos a recusas por IP, recusas por conta, início de bloqueio progressivo e saturação. Não há login, IP, perfil, credencial, cookie ou conteúdo de requisição na tabela. Um único trabalho em segundo plano agrega em memória e grava no máximo um lote a cada minuto. A remoção dos intervalos com mais de 30 dias usa a chave de tempo e só alcança essa tabela. A remoção ocorre enquanto o serviço e o banco estão disponíveis. Falha de gravação gera aviso com contagem acumulada sem confirmação. O processo descarta esse lote e continua aplicando limites. Um encerramento também pode perder os eventos ainda em memória. Os lotes já confirmados sobrevivem ao reinício e não reconstituem bloqueios. A auditoria administrativa mantém sua política própria.

Os testes de integração exigem PostgreSQL descartável e contas sintéticas.
