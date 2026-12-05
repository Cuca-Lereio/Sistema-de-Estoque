# Relatórios — 0.5.0

Acesso exclusivamente de administrador e gestor, no servidor e no menu. Operadores mantêm o painel operacional sem valores financeiros. 

GET /api/relatorios?inicio=AAAA-MM-DD&fim=AAAA-MM-DD&produtoId=...&tipo=...&antesDe=0&limite=50. Datas inclusivas, fuso America/Fortaleza, no máximo 366 dias, sem datas futuras. Produto e tipo opcionais. Entradas e saídas são unidades, incluindo respectivos ajustes. O gráfico preenche dias sem movimentação com zero. O histórico é paginado por ID, limite máximo 100. Os nomes de produto e autor são os atuais, não versões históricas.

A posição atual por categoria é saldo multiplicado pelo custo unitário atual, não receita nem valor histórico. A lista de produtos críticos inclui saldo menor ou igual ao mínimo. Esses dois blocos são independentes dos filtros de movimentação e mostram até 100 registros cada, com total explícito. Não há relatório histórico de custos.

GET /api/relatorios/movimentacoes.csv usa os filtros de movimentação, sem cursor, e exporta até 10.000 registros; 422 acima do limite, sem truncamento silencioso. CSV UTF-8 com BOM, separador ponto e vírgula, campos textuais entre aspas e neutralização de prefixos de fórmula. O arquivo não contém senhas nem tokens. Dados exportados permanecem sob responsabilidade do usuário. Não há exportação dos blocos de posição atual nesta etapa.

Consultas parametrizadas e autorização revalidada após bloqueio compartilhado das alterações administrativas, em READ COMMITTED. Os totais e gráfico usam a mesma agregação; outras consultas podem refletir movimentações concorrentes mais recentes. O relatório é operacional, não um fechamento contábil congelado. Índice de data via Flyway V3, sem apagar registros. Testes de integração verificam filtragem, cálculos, autorização de operador/anônimo, proteção de fórmulas e limites de parâmetros. Teste de navegador e carga permanecem pendentes.

## Revisão 0.5.1

CSV conserva o formato simples e usa datas DD/MM/AAAA HH:mm:ss e nomes de tipos em português. A opção Excel (.xlsx) utiliza o mesmo filtro, autorização e limite, com cabeçalhos formatados, larguras definidas, linhas alternadas, data numérica, quantidade numérica, filtros e congelamento de cabeçalho. Texto é gravado como inlineStr (não fórmulas), sem macros nem links externos. Pacote OOXML criado com ZIP da biblioteca padrão. Testes de estrutura, conteúdo e permissões; abertura no Excel ainda requer teste manual. A planilha exporta movimentações, não os outros blocos. Seletor de datas com dia/mês/ano separados, atalhos de período e validação; gráfico utiliza largura disponível e espaçamento de rótulos.

## Revisão 0.6.0

Gráfico prioriza rótulos dos períodos com movimentação respeitando distância mínima. Consulta de valores por mouse, teclado ou clique; agrupamento diário até 60 dias, semanal até 180 e mensal acima disso. A tabela diária permanece integral. Singular/plural corrigido no Excel.
