-- Preserva dependências atuais e os vínculos históricos registrados na auditoria.
ALTER TABLE public.auditoria DROP CONSTRAINT auditoria_acao_check;
ALTER TABLE public.auditoria ADD CONSTRAINT auditoria_acao_check
    CHECK (acao IN ('CRIAR','ALTERAR','REDEFINIR_SENHA','AJUSTAR_ESTOQUE','EXCLUIR'));

CREATE INDEX idx_auditoria_produto_categoria_antes ON public.auditoria ((antes->>'categoriaId'))
    WHERE entidade = 'PRODUTO';
CREATE INDEX idx_auditoria_produto_categoria_depois ON public.auditoria ((depois->>'categoriaId'))
    WHERE entidade = 'PRODUTO';

CREATE FUNCTION public.auditar_exclusao_categoria() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, public, pg_temp
AS $$
DECLARE
    autor bigint := nullif(current_setting('estoque.autor_auditoria', true), '')::bigint;
BEGIN
    -- A exclusão já detém o bloqueio da linha. A FK de produtos protege novos vínculos concorrentes.
    IF EXISTS (SELECT FROM public.produtos WHERE categoria_id = OLD.id)
       OR EXISTS (
           SELECT FROM public.auditoria
           WHERE entidade = 'PRODUTO'
             AND (antes->>'categoriaId' = OLD.id::text OR depois->>'categoriaId' = OLD.id::text)
       ) THEN
        RAISE foreign_key_violation USING MESSAGE = 'Categoria com vínculos atuais ou históricos';
    END IF;

    INSERT INTO public.auditoria (autor_id, autor_login, autor_nome, autor_perfil, entidade, entidade_id, acao, antes)
    VALUES (autor,
            (SELECT login FROM public.usuarios WHERE id = autor),
            (SELECT nome FROM public.usuarios WHERE id = autor),
            (SELECT perfil FROM public.usuarios WHERE id = autor),
            'CATEGORIA', OLD.id, 'EXCLUIR', public.auditar_estado('categorias', to_jsonb(OLD)));
    RETURN OLD;
END;
$$;

REVOKE EXECUTE ON FUNCTION public.auditar_exclusao_categoria() FROM PUBLIC;
CREATE TRIGGER auditoria_excluir_categoria BEFORE DELETE ON public.categorias
    FOR EACH ROW EXECUTE FUNCTION public.auditar_exclusao_categoria();

GRANT DELETE ON public.categorias TO estoque_app;
