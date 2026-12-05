CREATE TABLE usuarios (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    login varchar(80) NOT NULL UNIQUE CHECK (login = lower(btrim(login)) AND length(login) > 0),
    nome varchar(150) NOT NULL CHECK (length(btrim(nome)) > 0),
    senha_hash varchar(255) NOT NULL CHECK (length(senha_hash) > 0),
    perfil varchar(20) NOT NULL CHECK (perfil IN ('ADMINISTRADOR', 'GESTOR', 'OPERADOR')),
    ativo boolean NOT NULL DEFAULT true,
    criado_em timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE categorias (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nome varchar(100) NOT NULL UNIQUE CHECK (length(btrim(nome)) > 0),
    ativo boolean NOT NULL DEFAULT true
);
CREATE TABLE fornecedores (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nome varchar(150) NOT NULL CHECK (length(btrim(nome)) > 0),
    ativo boolean NOT NULL DEFAULT true
);
CREATE TABLE produtos (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sku varchar(60) NOT NULL UNIQUE CHECK (sku = upper(btrim(sku)) AND length(sku) > 0),
    nome varchar(150) NOT NULL CHECK (length(btrim(nome)) > 0),
    categoria_id bigint NOT NULL REFERENCES categorias(id),
    fornecedor_id bigint REFERENCES fornecedores(id),
    custo_unitario numeric(14,2) NOT NULL CHECK (custo_unitario >= 0 AND custo_unitario <= 999999999999.99),
    saldo integer NOT NULL DEFAULT 0 CHECK (saldo BETWEEN 0 AND 1000000000),
    estoque_minimo integer NOT NULL DEFAULT 0 CHECK (estoque_minimo BETWEEN 0 AND 1000000000),
    ativo boolean NOT NULL DEFAULT true
);
CREATE TABLE movimentacoes (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    operacao_id uuid NOT NULL UNIQUE,
    produto_id bigint NOT NULL REFERENCES produtos(id),
    autor_id bigint NOT NULL REFERENCES usuarios(id),
    tipo varchar(20) NOT NULL CHECK (tipo IN ('ENTRADA', 'SAIDA', 'AJUSTE_ENTRADA', 'AJUSTE_SAIDA')),
    quantidade integer NOT NULL CHECK (quantidade BETWEEN 1 AND 1000000000),
    saldo_anterior integer NOT NULL CHECK (saldo_anterior BETWEEN 0 AND 1000000000),
    saldo_posterior integer NOT NULL CHECK (saldo_posterior BETWEEN 0 AND 1000000000),
    justificativa varchar(500) NOT NULL CHECK (length(btrim(justificativa)) > 0),
    criado_em timestamptz NOT NULL DEFAULT now(),
    CHECK (
        (tipo IN ('ENTRADA','AJUSTE_ENTRADA') AND saldo_posterior = saldo_anterior + quantidade)
        OR
        (tipo IN ('SAIDA','AJUSTE_SAIDA') AND saldo_posterior = saldo_anterior - quantidade)
    )
);
CREATE INDEX idx_movimentacoes_produto_data ON movimentacoes(produto_id, criado_em DESC, id DESC);
CREATE INDEX idx_movimentacoes_autor ON movimentacoes(autor_id);
