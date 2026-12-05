
CREATE TABLE auditoria (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    criado_em timestamptz NOT NULL DEFAULT clock_timestamp(),
    autor_id bigint REFERENCES usuarios(id),
    autor_login varchar(80),
    autor_nome varchar(150),
    autor_perfil varchar(20),
    entidade varchar(20) NOT NULL CHECK (entidade IN ('USUARIO','PRODUTO','CATEGORIA','FORNECEDOR','MOVIMENTACAO')),
    entidade_id bigint NOT NULL,
    acao varchar(24) NOT NULL CHECK (acao IN ('CRIAR','ALTERAR','REDEFINIR_SENHA','AJUSTAR_ESTOQUE')),
    antes jsonb,
    depois jsonb
);
CREATE INDEX idx_auditoria_entidade_id ON auditoria(entidade,id DESC);
CREATE INDEX idx_auditoria_acao_id ON auditoria(acao,id DESC);
CREATE INDEX idx_auditoria_autor_id ON auditoria(autor_id,id DESC);

-- Whitelist explícita: nunca copia senha_hash, versão de sessão ou credenciais.
CREATE FUNCTION auditar_estado(tabela text, linha jsonb) RETURNS jsonb
LANGUAGE plpgsql AS $$
BEGIN
    IF linha IS NULL THEN RETURN NULL; END IF;
    CASE tabela
      WHEN 'usuarios' THEN RETURN jsonb_build_object('login',linha->'login','nome',linha->'nome','perfil',linha->'perfil','ativo',linha->'ativo');
      WHEN 'produtos' THEN RETURN jsonb_build_object('sku',linha->'sku','nome',linha->'nome','categoriaId',linha->'categoria_id','fornecedorId',linha->'fornecedor_id','custoUnitario',linha->'custo_unitario','estoqueMinimo',linha->'estoque_minimo','ativo',linha->'ativo');
      WHEN 'categorias','fornecedores' THEN RETURN jsonb_build_object('nome',linha->'nome','ativo',linha->'ativo');
      WHEN 'movimentacoes' THEN RETURN jsonb_build_object('produtoId',linha->'produto_id','tipo',linha->'tipo','quantidade',linha->'quantidade','saldoAnterior',linha->'saldo_anterior','saldoPosterior',linha->'saldo_posterior');
      ELSE RAISE EXCEPTION 'Entidade de auditoria inválida';
    END CASE;
END;
$$;

CREATE FUNCTION auditar_alteracao() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    origem text;
    anterior jsonb;
    posterior jsonb;
    evento text;
    entidade_registro text;
    autor bigint;
BEGIN
    origem := nullif(current_setting('estoque.autor_auditoria',true),'');
    IF origem IS NOT NULL THEN autor := origem::bigint; END IF;
    entidade_registro := CASE TG_TABLE_NAME WHEN 'usuarios' THEN 'USUARIO' WHEN 'produtos' THEN 'PRODUTO' WHEN 'categorias' THEN 'CATEGORIA' WHEN 'fornecedores' THEN 'FORNECEDOR' ELSE 'MOVIMENTACAO' END;
    posterior := auditar_estado(TG_TABLE_NAME,to_jsonb(NEW));
    IF TG_OP='UPDATE' THEN
        anterior := auditar_estado(TG_TABLE_NAME,to_jsonb(OLD));
        evento := 'ALTERAR';
        IF TG_TABLE_NAME='usuarios' THEN
            IF NEW.senha_hash IS DISTINCT FROM OLD.senha_hash THEN
                evento := 'REDEFINIR_SENHA';
                anterior := NULL;
                posterior := NULL;
            END IF;
        ELSIF anterior IS NOT DISTINCT FROM posterior THEN
            -- Atualizar somente saldo não duplica o histórico operacional.
            RETURN NEW;
        END IF;
    ELSE
        evento := 'CRIAR';
    END IF;
    IF TG_TABLE_NAME='movimentacoes' THEN
        IF NEW.tipo NOT IN ('AJUSTE_ENTRADA','AJUSTE_SAIDA') THEN RETURN NEW; END IF;
        evento := 'AJUSTAR_ESTOQUE';
    END IF;
    INSERT INTO auditoria(autor_id,autor_login,autor_nome,autor_perfil,entidade,entidade_id,acao,antes,depois)
    VALUES (autor,(SELECT login FROM usuarios WHERE id=autor),(SELECT nome FROM usuarios WHERE id=autor),(SELECT perfil FROM usuarios WHERE id=autor),entidade_registro,NEW.id,evento,anterior,posterior);
    RETURN NEW;
END;
$$;
CREATE TRIGGER auditoria_usuarios AFTER INSERT OR UPDATE ON usuarios FOR EACH ROW EXECUTE FUNCTION auditar_alteracao();
CREATE TRIGGER auditoria_produtos AFTER INSERT OR UPDATE ON produtos FOR EACH ROW EXECUTE FUNCTION auditar_alteracao();
CREATE TRIGGER auditoria_categorias AFTER INSERT OR UPDATE ON categorias FOR EACH ROW EXECUTE FUNCTION auditar_alteracao();
CREATE TRIGGER auditoria_fornecedores AFTER INSERT OR UPDATE ON fornecedores FOR EACH ROW EXECUTE FUNCTION auditar_alteracao();
CREATE TRIGGER auditoria_ajustes AFTER INSERT ON movimentacoes FOR EACH ROW EXECUTE FUNCTION auditar_alteracao();

CREATE FUNCTION impedir_edicao_auditoria() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Registros de auditoria não podem ser alterados ou removidos';
END;
$$;
CREATE TRIGGER auditoria_somente_acrescimo BEFORE UPDATE OR DELETE OR TRUNCATE ON auditoria FOR EACH STATEMENT EXECUTE FUNCTION impedir_edicao_auditoria();
