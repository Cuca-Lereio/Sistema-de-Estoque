# Padrões de interface

- Confirmações breves e específicas, com fechamento manual e automático após quatro segundos, sem deslocar formulários.
- Erros permanecem visíveis até fechar ou iniciar nova operação; não ocultar falhas automaticamente.
- Ações de gravação com indicador de progresso, bloqueio contra reenvio simultâneo e navegação durante envio.
- Preservar os formulários e os dados já carregados durante atualizações de listas; não limpar campos em caso de falha, exceto quando houver motivo de segurança.
- Evitar instruções redundantes e textos decorativos que não ajudem a tarefa.
- Para futuros modais: botão X destacado no canto superior externo, ícone centralizado, conteúdo com rolagem e ações fixas no rodapé; confirmação integrada ao sistema, não alertas nativos.
- Verificar os fluxos no navegador, inclusive teclado, foco, telas pequenas e erros de rede.

A revisão 0.4.1 implementa notificações temporárias, fechamento manual de erros, mensagens específicas, proteção de envio concorrente e redução de substituição visual de listas durante atualização. Modais ainda não foram introduzidos. Não se trata de auditoria completa de acessibilidade.

## Revisão 0.4.2

Marca vetorial local reutilizada no login, barra lateral e favicon. Destaque para estoque baixo, tipos de movimentação diferenciados por cor e texto, campo de justificativa multilinha e seletor mais largo. Histórico passa a exibir o nome atual do autor, sem senha ou dados de autenticação. Erro de saldo insuficiente usa o saldo verificado na transação pelo servidor; outras falhas continuam genéricas quando necessário. Confirmações temporárias e erros fecháveis preservados. Não há mudança de esquema.

## Revisão 0.5.1

Senha: botão próprio acessível, senha mascarada por padrão, remascarar ao perder foco da janela ou sair do campo, sem persistência. Erros de credenciais distintos de sessão expirada e falhas de serviço; não revelar existência de contas. Menu fixo no desktop, navegação inicia página no topo. Datas em seletores separados e gráfico responsivo; exportação Excel além do CSV. Teste visual no navegador ainda necessário.
