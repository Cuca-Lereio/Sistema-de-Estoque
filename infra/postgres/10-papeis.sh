#!/bin/sh
set -eu
: "${ESTOQUE_MIGRACAO_SENHA:?}" "${ESTOQUE_APP_SENHA:?}" "${POSTGRES_PASSWORD:?}"
if [ "$ESTOQUE_MIGRACAO_SENHA" = "$ESTOQUE_APP_SENHA" ] || [ "$ESTOQUE_MIGRACAO_SENHA" = "$POSTGRES_PASSWORD" ] || [ "$ESTOQUE_APP_SENHA" = "$POSTGRES_PASSWORD" ]; then
    echo 'Os três papéis precisam de senhas distintas.' >&2
    exit 1
fi
psql -X -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'SQL'
\getenv migracao ESTOQUE_MIGRACAO_SENHA
\getenv aplicacao ESTOQUE_APP_SENHA
BEGIN;
CREATE ROLE estoque_migracao LOGIN PASSWORD :'migracao';
CREATE ROLE estoque_app LOGIN PASSWORD :'aplicacao';
REVOKE CREATE, TEMPORARY ON DATABASE :"DBNAME" FROM PUBLIC;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO estoque_migracao;
GRANT USAGE ON SCHEMA public TO estoque_app;
COMMIT;
SQL
