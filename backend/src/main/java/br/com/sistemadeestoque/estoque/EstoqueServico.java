package br.com.sistemadeestoque.estoque;

import br.com.sistemadeestoque.seguranca.Identidade;
import br.com.sistemadeestoque.auditoria.ContextoAuditoria;
import br.com.sistemadeestoque.usuarios.UsuariosServico;
import java.math.BigDecimal;
import java.sql.SQLException;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class EstoqueServico {
    private final JdbcTemplate banco;
    private final UsuariosServico usuarios;
    public EstoqueServico(JdbcTemplate banco, UsuariosServico usuarios) { this.banco=banco; this.usuarios=usuarios; }
    public record Cadastro(long id,String nome,boolean ativo) {}
    public record Produto(long id,String sku,String nome,long categoriaId,Long fornecedorId,
        BigDecimal custoUnitario,int saldo,int estoqueMinimo,boolean ativo) {}
    public enum Tipo { ENTRADA, SAIDA, AJUSTE_ENTRADA, AJUSTE_SAIDA }
    public record Movimento(long id,UUID operacaoId,long produtoId,long autorId,String autorNome,Tipo tipo,int quantidade,
        int saldoAnterior,int saldoPosterior,String justificativa,java.time.OffsetDateTime criadoEm) {}

    private void falha(HttpStatus status) { throw new ResponseStatusException(status); }
    private boolean gestor(Identidade i) { return Set.of("ADMINISTRADOR","GESTOR").contains(i.perfil()); }
    private void verificar(Identidade i,boolean exigeGestor) {
        if (i==null || !usuarios.sessaoValida(i) || (exigeGestor && !gestor(i))) falha(HttpStatus.FORBIDDEN);
    }
    private void bloquear(Identidade i,boolean exigeGestor) {
        // Compatível com o bloqueio exclusivo das alterações administrativas.
        banco.execute("SELECT pg_advisory_xact_lock_shared(582019)");
        verificar(i,exigeGestor);
        ContextoAuditoria.definir(banco,i);
    }
    private String nome(String valor,int max) {
        if(valor==null || valor.isBlank() || valor.length()>max) falha(HttpStatus.BAD_REQUEST);
        return valor.strip();
    }
    private void pagina(long depois,int limite) {
        if(depois<0 || limite<1 || limite>100) falha(HttpStatus.BAD_REQUEST);
    }
    private String tabela(boolean fornecedor) { return fornecedor?"fornecedores":"categorias"; }
    public List<Cadastro> cadastros(Identidade i,boolean fornecedor,long depois,int limite) {
        verificar(i,false);pagina(depois,limite);
        return banco.query("SELECT id,nome,ativo FROM "+tabela(fornecedor)+" WHERE id>? ORDER BY id LIMIT ?",
            (r,n)->new Cadastro(r.getLong(1),r.getString(2),r.getBoolean(3)),depois,limite);
    }
    @Transactional
    public Cadastro criarCadastro(Identidade i,boolean fornecedor,String nome) {
        bloquear(i,true);String limpo=nome(nome,fornecedor?150:100);
        Long id=banco.queryForObject("INSERT INTO "+tabela(fornecedor)+"(nome) VALUES (?) RETURNING id",Long.class,limpo);
        return new Cadastro(id,limpo,true);
    }
    @Transactional
    public void alterarCadastro(Identidade i,boolean fornecedor,long id,String nome,boolean ativo) {
        bloquear(i,true);
        if(banco.update("UPDATE "+tabela(fornecedor)+" SET nome=?,ativo=? WHERE id=?",nome(nome,fornecedor?150:100),ativo,id)==0) falha(HttpStatus.NOT_FOUND);
    }
    public static final class CategoriaVinculada extends ResponseStatusException {
        public CategoriaVinculada() { super(HttpStatus.CONFLICT); }
    }

    @Transactional
    public void excluirCategoria(Identidade i,long id) {
        bloquear(i,true);
        if (!"ADMINISTRADOR".equals(i.perfil())) falha(HttpStatus.FORBIDDEN);
        if (id <= 0) falha(HttpStatus.BAD_REQUEST);
        try {
            if (banco.update("DELETE FROM categorias WHERE id=?",id)==0) falha(HttpStatus.NOT_FOUND);
        } catch (DataIntegrityViolationException e) {
            if (e.getMostSpecificCause() instanceof SQLException causa && "23503".equals(causa.getSQLState())) {
                throw new CategoriaVinculada();
            }
            throw e;
        }
    }

    private Produto lerProduto(long id,boolean bloquear) {
        return banco.query("SELECT id,sku,nome,categoria_id,fornecedor_id,custo_unitario,saldo,estoque_minimo,ativo FROM produtos WHERE id=?"+(bloquear?" FOR UPDATE":""),
            (r,n)->new Produto(r.getLong(1),r.getString(2),r.getString(3),r.getLong(4),r.getObject(5,Long.class),r.getBigDecimal(6),r.getInt(7),r.getInt(8),r.getBoolean(9)),id)
            .stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    private Map<String,Object> publico(Produto p,boolean custo) {
        Map<String,Object> m=new LinkedHashMap<>();
        m.put("id",p.id());m.put("sku",p.sku());m.put("nome",p.nome());m.put("categoriaId",p.categoriaId());m.put("fornecedorId",p.fornecedorId());
        m.put("saldo",p.saldo());m.put("estoqueMinimo",p.estoqueMinimo());m.put("ativo",p.ativo());
        if(custo) m.put("custoUnitario",p.custoUnitario().toPlainString());
        return m;
    }
    public List<Map<String,Object>> produtos(Identidade i,long depois,int limite,String busca) {
        verificar(i,false);pagina(depois,limite);
        if(busca==null || busca.length()>100) falha(HttpStatus.BAD_REQUEST);
        return banco.query("SELECT id,sku,nome,categoria_id,fornecedor_id,custo_unitario,saldo,estoque_minimo,ativo FROM produtos WHERE id>? AND (strpos(lower(nome),lower(?))>0 OR strpos(lower(sku),lower(?))>0 OR ?='') ORDER BY id LIMIT ?",
            (r,n)->publico(new Produto(r.getLong(1),r.getString(2),r.getString(3),r.getLong(4),r.getObject(5,Long.class),r.getBigDecimal(6),r.getInt(7),r.getInt(8),r.getBoolean(9)),gestor(i)),depois,busca,busca,busca,limite);
    }
    private void validarProduto(String sku,Long categoria,Long fornecedor,BigDecimal custo,Integer minimo) {
        if(sku==null || !sku.strip().toUpperCase(Locale.ROOT).matches("[A-Z0-9][A-Z0-9._-]{0,59}") ||
            categoria==null || categoria<=0 || custo==null || custo.signum()<0 || custo.scale()>2 || custo.compareTo(new BigDecimal("999999999999.99"))>0 ||
            minimo==null || minimo<0 || minimo>1000000000) falha(HttpStatus.BAD_REQUEST);
        // SHARE impede desativação concorrente durante o cadastro.
        if(banco.query("SELECT id FROM categorias WHERE id=? AND ativo FOR SHARE",(r,n)->r.getLong(1),categoria).isEmpty()) falha(HttpStatus.BAD_REQUEST);
        if(fornecedor!=null && banco.query("SELECT id FROM fornecedores WHERE id=? AND ativo FOR SHARE",(r,n)->r.getLong(1),fornecedor).isEmpty()) falha(HttpStatus.BAD_REQUEST);
    }
    @Transactional
    public Map<String,Object> criarProduto(Identidade i,String sku,String nome,Long categoria,Long fornecedor,BigDecimal custo,Integer minimo) {
        bloquear(i,true);validarProduto(sku,categoria,fornecedor,custo,minimo);
        Long id=banco.queryForObject("INSERT INTO produtos(sku,nome,categoria_id,fornecedor_id,custo_unitario,estoque_minimo) VALUES (?,?,?,?,?,?) RETURNING id",Long.class,sku.strip().toUpperCase(Locale.ROOT),nome(nome,150),categoria,fornecedor,custo,minimo);
        return publico(lerProduto(id,false),true);
    }
    @Transactional
    public Map<String,Object> alterarProduto(Identidade i,long id,String sku,String nome,Long categoria,Long fornecedor,BigDecimal custo,Integer minimo,boolean ativo) {
        bloquear(i,true);validarProduto(sku,categoria,fornecedor,custo,minimo);Produto anterior=lerProduto(id,true);
        if(!ativo && anterior.saldo()!=0) falha(HttpStatus.CONFLICT);
        banco.update("UPDATE produtos SET sku=?,nome=?,categoria_id=?,fornecedor_id=?,custo_unitario=?,estoque_minimo=?,ativo=? WHERE id=?",
            sku.strip().toUpperCase(Locale.ROOT),nome(nome,150),categoria,fornecedor,custo,minimo,ativo,id);
        return publico(lerProduto(id,false),true);
    }
    public static final class SaldoInsuficiente extends ResponseStatusException {
        private final int saldo;
        public SaldoInsuficiente(int saldo) { super(HttpStatus.CONFLICT); this.saldo=saldo; }
        public int saldo() { return saldo; }
    }
    private static final String CONSULTA_MOVIMENTO = "SELECT m.*,u.nome AS autor_nome FROM movimentacoes m JOIN usuarios u ON u.id=m.autor_id";
    private Movimento mapaMov(java.sql.ResultSet r) throws java.sql.SQLException {
        return new Movimento(r.getLong("id"),r.getObject("operacao_id",UUID.class),r.getLong("produto_id"),r.getLong("autor_id"),r.getString("autor_nome"),
            Tipo.valueOf(r.getString("tipo")),r.getInt("quantidade"),r.getInt("saldo_anterior"),r.getInt("saldo_posterior"),
            r.getString("justificativa"),r.getObject("criado_em",java.time.OffsetDateTime.class));
    }
    @Transactional
    public Movimento movimentar(Identidade i,UUID operacao,long produto,Tipo tipo,Integer quantidade,String justificativa) {
        bloquear(i,false);
        if(operacao==null || produto<=0 || tipo==null || quantidade==null || quantidade<1 || quantidade>1000000000) falha(HttpStatus.BAD_REQUEST);
        if((tipo==Tipo.AJUSTE_ENTRADA || tipo==Tipo.AJUSTE_SAIDA) && !gestor(i)) falha(HttpStatus.FORBIDDEN);
        String motivo=nome(justificativa,500);
        // Bloqueio por chave de idempotência, antes do bloqueio da linha do produto.
        banco.query("SELECT pg_advisory_xact_lock(hashtextextended(?,0))",r->null,operacao.toString());
        var existente=banco.query(CONSULTA_MOVIMENTO+" WHERE m.operacao_id=?",(r,n)->mapaMov(r),operacao);
        if(!existente.isEmpty()){
            var m=existente.getFirst();
            if(m.autorId()!=i.id() || m.produtoId()!=produto || m.tipo()!=tipo || m.quantidade()!=quantidade || !m.justificativa().equals(motivo)) falha(HttpStatus.CONFLICT);
            return m;
        }
        Produto p=lerProduto(produto,true);
        if(!p.ativo()) falha(HttpStatus.CONFLICT);
        long novo=(long)p.saldo()+((tipo==Tipo.ENTRADA||tipo==Tipo.AJUSTE_ENTRADA)?quantidade:-quantidade);
        if(novo<0) throw new SaldoInsuficiente(p.saldo());
        if(novo>1000000000) falha(HttpStatus.CONFLICT);
        banco.update("UPDATE produtos SET saldo=? WHERE id=?",(int)novo,produto);
        Long movimentoId=banco.queryForObject("INSERT INTO movimentacoes(operacao_id,produto_id,autor_id,tipo,quantidade,saldo_anterior,saldo_posterior,justificativa) VALUES (?,?,?,?,?,?,?,?) RETURNING id",
            Long.class,operacao,produto,i.id(),tipo.name(),quantidade,p.saldo(),(int)novo,motivo);
        return banco.queryForObject(CONSULTA_MOVIMENTO+" WHERE m.id=?",(r,n)->mapaMov(r),movimentoId);
    }
    public List<Movimento> movimentos(Identidade i,long antes,int limite) {
        verificar(i,false);pagina(antes,limite);
        return banco.query(CONSULTA_MOVIMENTO+" WHERE (?=0 OR m.id<?) ORDER BY m.id DESC LIMIT ?",(r,n)->mapaMov(r),antes,antes,limite);
    }
    public Map<String,Object> painel(Identidade i) {
        verificar(i,false);
        return banco.queryForObject("SELECT count(*) AS produtos,coalesce(sum(saldo),0) AS unidades,count(*) FILTER(WHERE saldo<=estoque_minimo) AS alertas,coalesce(sum(custo_unitario*saldo),0) AS valor FROM produtos WHERE ativo",
            (r,n)->{Map<String,Object> m=new LinkedHashMap<>();m.put("produtos",r.getLong("produtos"));m.put("unidades",r.getLong("unidades"));m.put("alertas",r.getLong("alertas"));if(gestor(i))m.put("valorEstoque",r.getBigDecimal("valor").toPlainString());return m;});
    }
}
