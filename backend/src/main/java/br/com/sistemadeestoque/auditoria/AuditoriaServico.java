package br.com.sistemadeestoque.auditoria;

import br.com.sistemadeestoque.seguranca.Identidade;
import br.com.sistemadeestoque.usuarios.UsuariosServico;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuditoriaServico {
    private final JdbcTemplate banco;
    private final UsuariosServico usuarios;
    public AuditoriaServico(JdbcTemplate banco,UsuariosServico usuarios){this.banco=banco;this.usuarios=usuarios;}
    public enum Entidade { USUARIO,PRODUTO,CATEGORIA,FORNECEDOR,MOVIMENTACAO }
    public enum Acao { CRIAR,ALTERAR,REDEFINIR_SENHA,AJUSTAR_ESTOQUE,EXCLUIR }
    public record Evento(long id,OffsetDateTime criadoEm,Long autorId,String autorLogin,String autorNome,String autorPerfil,
                         String entidade,long entidadeId,String acao,String antes,String depois){}
    public record Pagina(List<Evento> registros,Long proximo){}
    @Transactional
    public Pagina consultar(Identidade i,Entidade entidade,Acao acao,String autor,long antes,int limite){
        banco.execute("SELECT pg_advisory_xact_lock_shared(582019)");
        if(i==null||!"ADMINISTRADOR".equals(i.perfil())||!usuarios.sessaoValida(i))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if(antes<0||limite<1||limite>100||autor.length()>80)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var args=new ArrayList<Object>();
        StringBuilder sql=new StringBuilder("SELECT id,criado_em,autor_id,autor_login,autor_nome,autor_perfil,entidade,entidade_id,acao,antes::text,depois::text FROM auditoria WHERE true");
        if(entidade!=null){sql.append(" AND entidade=?");args.add(entidade.name());}
        if(acao!=null){sql.append(" AND acao=?");args.add(acao.name());}
        if(!autor.isBlank()){sql.append(" AND autor_login=?");args.add(UsuariosServico.normalizarLogin(autor));}
        if(antes>0){sql.append(" AND id<?");args.add(antes);}
        sql.append(" ORDER BY id DESC LIMIT ?");args.add(limite+1);
        var eventos=banco.query(sql.toString(),(r,n)->new Evento(r.getLong(1),r.getObject(2,OffsetDateTime.class),r.getObject(3,Long.class),r.getString(4),r.getString(5),r.getString(6),r.getString(7),r.getLong(8),r.getString(9),r.getString(10),r.getString(11)),args.toArray());
        return new Pagina(List.copyOf(eventos.subList(0,Math.min(limite,eventos.size()))),eventos.size()>limite?eventos.get(limite-1).id():null);
    }
}
