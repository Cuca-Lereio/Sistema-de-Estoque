CREATE TABLE eventos_login (
    minuto timestamptz PRIMARY KEY,
    por_ip bigint NOT NULL CHECK (por_ip >= 0),
    por_conta bigint NOT NULL CHECK (por_conta >= 0),
    progressoes bigint NOT NULL CHECK (progressoes >= 0),
    capacidade bigint NOT NULL CHECK (capacidade >= 0)
);
