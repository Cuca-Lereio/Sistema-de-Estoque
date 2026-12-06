# Infraestrutura da v0.7.1

## Papéis e inicialização

O contêiner do banco provisiona `estoque_migracao` e `estoque_app` na criação do volume. Cada papel utiliza uma senha distinta. O serviço `migrar` executa o Flyway com o primeiro papel e termina. O serviço HTTP recebe somente a senha de `estoque_app` e depende do sucesso da migração. Os dois processos Java executam como UID 10001, com todas as capabilities removidas e com `no-new-privileges`. O entrypoint oficial do PostgreSQL precisa preparar o diretório de dados e trocar de usuário durante a inicialização.

A V6 atribui os privilégios de negócio à aplicação. A tabela de auditoria permite leitura pelo serviço. O gatilho usa os privilégios do migrador e um caminho de esquemas fixo para inserir registros. O papel de execução não possui o esquema nem as tabelas. A atribuição do autor das novas ações continua dependendo da identidade informada pelo backend na transação. Uma credencial administrativa do banco, acesso ao Docker ou comprometimento do migrador permite alterar esses controles.

## Migração de uma instalação anterior

1. Planeje uma janela sem gravações e preserve o volume, a imagem e um backup verificado da versão de origem. Registre a versão do servidor, a codificação, a ordenação e as contagens de negócio. Use um projeto Compose separado e um volume novo.
2. Gere um arquivo de formato personalizado com `pg_dump -Fc` para o banco da aplicação. Proteja o arquivo como dado confidencial. Inicialize somente o serviço `banco` no projeto de destino. Confira a criação dos dois papéis.
3. Restaure o arquivo no banco vazio do destino com `pg_restore --exit-on-error --single-transaction --no-owner --no-acl --role=estoque_migracao`, usando uma conexão administrativa ao destino. Isso recria os objetos com o proprietário correto. Os privilégios específicos de extensões ou objetos adicionados localmente exigem revisão própria.
4. Confira o histórico do Flyway, as contagens, saldos e dados de auditoria na cópia. Execute o serviço `migrar`, confira a versão V6 e inicie `sistema`. Valide autenticação, permissões e uma movimentação sintética no ensaio. Autorize a troca de ambiente somente após a conferência.
5. Antes da entrada de novas gravações, o ambiente preservado permite retornar à versão anterior. Depois da entrada de gravações, voltar a um snapshot antigo perde as mudanças posteriores. Para uma reversão apenas do binário, mantenha o banco V6, use o papel de aplicação e desative o Flyway da v0.7.0 com `SPRING_FLYWAY_ENABLED=false`. A reversão do binário retira os limites progressivos e o registro de eventos implementados na etapa A.

Para restaurar um backup produzido já em V6, provisione os mesmos papéis no destino e preserve os proprietários e ACLs do dump. Valide o histórico de migração, os totais, o conteúdo da auditoria e os privilégios de leitura da aplicação antes de abrir o serviço.

## Imagens e dependências

O runtime mantém o Temurin 25 e inicia Java diretamente. O Dockerfile remove o supervisor Pebble da imagem. O PostgreSQL mantém a série 18 sobre Debian trixie. O build aplica as atualizações assinadas disponíveis da distribuição, confere a versão mínima corrigida de libssl e recompila gosu a partir da revisão fixada do projeto oficial, com a imagem Go fixada por digest. A atualização do OpenSSL para 3.5.10 cobre o aviso Debian DSA-6682-1, incluindo CVE-2026-107493, CVE-2026-107496 e CVE-2026-84786. O gosu 1.20 usa Go 1.27.4 e `golang.org/x/sys` 0.44.0. O build distribui apenas o sistema de arquivos final de cada runtime para excluir também as cópias anteriores dos binários nas camadas.

A redução de dependências opcionais deixou 51 ocorrências no Docker Scout para Linux amd64, 8 médias e 43 baixas. O [inventário agrupado](auditoria-imagem-postgres.md) descreve a exposição e as decisões para cada CVE. A [investigação do runtime mínimo](investigacao-runtime-postgres.md) reúne as medições e as limitações da variante experimental. As atualizações APT variam ao longo do tempo. Registre e analise o digest da imagem construída antes de cada publicação.

O build e a CI instalam as dependências do frontend com `npm ci`. Mudanças no arquivo de bloqueio exigem revisão junto com o manifesto. A compilação verifica tipos com TypeScript antes de gerar os arquivos estáticos.
