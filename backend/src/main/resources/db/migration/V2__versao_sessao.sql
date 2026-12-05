ALTER TABLE usuarios ADD COLUMN versao_sessao bigint NOT NULL DEFAULT 0 CHECK (versao_sessao >= 0);
