-- A elevação vale somente durante o gatilho. Apenas o migrador cria objetos em public.
DO $$
BEGIN
    IF current_user <> 'estoque_migracao' THEN
        RAISE EXCEPTION 'Execute as migrações com o papel estoque_migracao';
    END IF;
END;
$$;

ALTER FUNCTION public.auditar_alteracao() SECURITY DEFINER;
ALTER FUNCTION public.auditar_alteracao() SET search_path = pg_catalog, public, pg_temp;
REVOKE EXECUTE ON FUNCTION public.auditar_alteracao(), public.auditar_estado(text,jsonb),
    public.impedir_edicao_auditoria() FROM PUBLIC;

GRANT SELECT, INSERT, UPDATE ON public.usuarios, public.produtos, public.categorias,
    public.fornecedores TO estoque_app;
GRANT SELECT, INSERT ON public.movimentacoes TO estoque_app;
GRANT SELECT ON public.auditoria TO estoque_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.eventos_login TO estoque_app;
