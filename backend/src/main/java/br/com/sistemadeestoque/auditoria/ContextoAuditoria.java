package br.com.sistemadeestoque.auditoria;

import br.com.sistemadeestoque.seguranca.Identidade;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

public final class ContextoAuditoria {
    private ContextoAuditoria(){}
    public static void definir(JdbcTemplate banco,Identidade autor){
        if(!TransactionSynchronizationManager.isActualTransactionActive())throw new IllegalStateException("Auditoria exige transação");
        banco.queryForObject("SELECT set_config('estoque.autor_auditoria',?,true)",String.class,Long.toString(autor.id()));
    }
}
