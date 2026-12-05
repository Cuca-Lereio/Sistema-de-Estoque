package br.com.sistemadeestoque.estoque;

import br.com.sistemadeestoque.seguranca.Identidade;
import br.com.sistemadeestoque.usuarios.UsuariosServico;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RelatoriosServico {
    private final JdbcTemplate banco;
    private final UsuariosServico usuarios;
    public static final String FUSO="America/Fortaleza";
    private static final ZoneId ZONA=ZoneId.of(FUSO);
    private static final int MAX_EXPORTACAO=10000;
    public RelatoriosServico(JdbcTemplate banco,UsuariosServico usuarios){this.banco=banco;this.usuarios=usuarios;}
    public record Filtro(LocalDate inicio,LocalDate fim,Long produto,EstoqueServico.Tipo tipo){}
    public record Dia(LocalDate dia,long entradas,long saidas,long registros){}
    public record Linha(long id,String data,String sku,String produto,String tipo,int quantidade,int anterior,int posterior,String autor,String justificativa){}
    public record Categoria(String nome,long produtos,long unidades,String valor){}
    public record Critico(long id,String sku,String nome,int saldo,int minimo){}
    public record Relatorio(String fuso,List<Dia> serie,long entradas,long saidas,long registros,List<Linha> movimentos,Long proximo,
        List<Categoria> categorias,long totalCategorias,List<Critico> criticos,long totalCriticos){}

    private void autorizar(Identidade i){
        banco.execute("SELECT pg_advisory_xact_lock_shared(582019)");
        if(i==null || !Set.of("ADMINISTRADOR","GESTOR").contains(i.perfil()) || !usuarios.sessaoValida(i))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    private void validar(Filtro f){
        if(f.inicio()==null || f.fim()==null || f.inicio().isBefore(LocalDate.of(2000,1,1)) || f.fim().isAfter(LocalDate.now(ZONA)) ||
          f.fim().isBefore(f.inicio()) || ChronoUnit.DAYS.between(f.inicio(),f.fim())>365 || (f.produto()!=null && f.produto()<=0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }
    private record Consulta(String onde,List<Object> args){}
    private Consulta consulta(Filtro f){
        var args=new ArrayList<Object>();
        args.add(f.inicio().atStartOfDay(ZONA).toOffsetDateTime());
        args.add(f.fim().plusDays(1).atStartOfDay(ZONA).toOffsetDateTime());
        String onde=" WHERE m.criado_em>=? AND m.criado_em<?";
        if(f.produto()!=null){onde+=" AND m.produto_id=?";args.add(f.produto());}
        if(f.tipo()!=null){onde+=" AND m.tipo=?";args.add(f.tipo().name());}
        return new Consulta(onde,args);
    }
    private List<Linha> linhas(Consulta c,long antes,int limite){
        var args=new ArrayList<>(c.args());
        String cursor="";
        if(antes>0){cursor=" AND m.id<?";args.add(antes);}
        args.add(limite);
        return banco.query("SELECT m.id,m.criado_em,p.sku,p.nome AS produto,m.tipo,m.quantidade,m.saldo_anterior,m.saldo_posterior,u.nome AS autor,m.justificativa FROM movimentacoes m JOIN produtos p ON p.id=m.produto_id JOIN usuarios u ON u.id=m.autor_id"+c.onde()+cursor+" ORDER BY m.id DESC LIMIT ?",
          (r,n)->new Linha(r.getLong("id"),r.getObject("criado_em",OffsetDateTime.class).atZoneSameInstant(ZONA).toOffsetDateTime().toString(),r.getString("sku"),r.getString("produto"),r.getString("tipo"),r.getInt("quantidade"),r.getInt("saldo_anterior"),r.getInt("saldo_posterior"),r.getString("autor"),r.getString("justificativa")),args.toArray());
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Relatorio consultar(Identidade i,Filtro f,long antes,int limite){
        autorizar(i);validar(f);
        if(antes<0 || limite<1 || limite>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var c=consulta(f);
        var dias=banco.query("SELECT (m.criado_em AT TIME ZONE 'America/Fortaleza')::date AS dia,coalesce(sum(m.quantidade) FILTER(WHERE m.tipo IN ('ENTRADA','AJUSTE_ENTRADA')),0) AS entradas,coalesce(sum(m.quantidade) FILTER(WHERE m.tipo IN ('SAIDA','AJUSTE_SAIDA')),0) AS saidas,count(*) AS registros FROM movimentacoes m"+c.onde()+" GROUP BY 1 ORDER BY 1",
          (r,n)->new Dia(r.getObject("dia",LocalDate.class),r.getLong("entradas"),r.getLong("saidas"),r.getLong("registros")),c.args().toArray());
        Map<LocalDate,Dia> mapa=new HashMap<>();dias.forEach(d->mapa.put(d.dia(),d));
        var serie=f.inicio().datesUntil(f.fim().plusDays(1)).map(d->mapa.getOrDefault(d,new Dia(d,0,0,0))).toList();
        long total=serie.stream().mapToLong(Dia::registros).sum();
        var movimentos=linhas(c,antes,limite+1);
        Long proximo=movimentos.size()>limite?movimentos.get(limite-1).id():null;
        var categorias=banco.query("SELECT c.nome,count(*) AS produtos,sum(p.saldo) AS unidades,sum(p.saldo*p.custo_unitario) AS valor FROM produtos p JOIN categorias c ON c.id=p.categoria_id WHERE p.ativo GROUP BY c.id,c.nome ORDER BY valor DESC,c.id LIMIT 100",
          (r,n)->new Categoria(r.getString("nome"),r.getLong("produtos"),r.getLong("unidades"),r.getBigDecimal("valor").toPlainString()));
        long totalCategorias=banco.queryForObject("SELECT count(DISTINCT categoria_id) FROM produtos WHERE ativo",Long.class);
        var criticos=banco.query("SELECT id,sku,nome,saldo,estoque_minimo FROM produtos WHERE ativo AND saldo<=estoque_minimo ORDER BY saldo,id LIMIT 100",
          (r,n)->new Critico(r.getLong(1),r.getString(2),r.getString(3),r.getInt(4),r.getInt(5)));
        long totalCriticos=banco.queryForObject("SELECT count(*) FROM produtos WHERE ativo AND saldo<=estoque_minimo",Long.class);
        return new Relatorio(FUSO,serie,serie.stream().mapToLong(Dia::entradas).sum(),serie.stream().mapToLong(Dia::saidas).sum(),total,
            List.copyOf(movimentos.subList(0,Math.min(limite,movimentos.size()))),proximo,categorias,totalCategorias,criticos,totalCriticos);
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public byte[] exportar(Identidade i,Filtro f){
        autorizar(i);validar(f);
        var dados=dadosExportacao(f);
        var csv=new StringBuilder("\uFEFFID;Data;SKU;Produto;Tipo;Quantidade;Saldo anterior;Saldo posterior;Autor;Justificativa\r\n");
        for(var l:dados){
            csv.append(l.id()).append(';').append(celula(dataLocal(l.data()))).append(';').append(celula(l.sku())).append(';').append(celula(l.produto())).append(';')
            .append(celula(rotuloTipo(l.tipo()))).append(';').append(l.quantidade()).append(';').append(l.anterior()).append(';').append(l.posterior()).append(';')
            .append(celula(l.autor())).append(';').append(celula(l.justificativa())).append("\r\n");
        }
        return csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
    private List<Linha> dadosExportacao(Filtro f){
        var dados=linhas(consulta(f),0,MAX_EXPORTACAO+1);
        if(dados.size()>MAX_EXPORTACAO)throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
        return dados;
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public byte[] exportarExcel(Identidade i,Filtro f){
        autorizar(i);validar(f);
        return PlanilhaMovimentos.gerar(dadosExportacao(f),f);
    }
    static String dataLocal(String data){
        return OffsetDateTime.parse(data).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
    }
    static String rotuloTipo(String tipo){
        return switch(tipo){case "ENTRADA"->"Entrada";case "SAIDA"->"Saída";case "AJUSTE_ENTRADA"->"Ajuste de entrada";case "AJUSTE_SAIDA"->"Ajuste de saída";default->tipo;};
    }
    // Neutraliza fórmulas em campos textuais e escapa delimitadores/aspas.
    static String celula(String valor){
        String limpo=valor.replace("\u0000","");
        String inicio=limpo.stripLeading();
        if((!inicio.isEmpty() && "=+-@".indexOf(inicio.charAt(0))>=0) || (!limpo.isEmpty() && Character.isISOControl(limpo.charAt(0))))
            limpo="'"+limpo;
        return "\""+limpo.replace("\"","\"\"")+"\"";
    }
}
