package br.com.sistemadeestoque.seguranca;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.springframework.web.filter.OncePerRequestFilter;

/** Limites de entrada da API síncrona antes de CSRF. */
public final class LimitesApi extends OncePerRequestFilter {
    static final int MAX_CORPO=64*1024;
    private static final int MAX_IPS=10000;
    private final Map<String,Janela> ips=new HashMap<>();
    private final Semaphore simultaneas=new Semaphore(32);
    private final Semaphore exportacoes=new Semaphore(2);
    private record Janela(long expira,int usos){}
    private synchronized boolean autorizar(String ip){
        long agora=System.currentTimeMillis();
        var j=ips.get(ip);
        if(j==null||j.expira()<=agora){
            if(ips.size()>=MAX_IPS)ips.values().removeIf(v->v.expira()<=agora);
            if(ips.size()>=MAX_IPS&&!ips.containsKey(ip))return false;
            ips.put(ip,new Janela(agora+60000,1));return true;
        }
        if(j.usos()>=600)return false;
        ips.put(ip,new Janela(j.expira(),j.usos()+1));return true;
    }
    private void negar(HttpServletResponse res,int status){
        res.setStatus(status);
        res.setHeader("Cache-Control","no-store");
        res.setHeader("X-Content-Type-Options","nosniff");
        if(status==429||status==503)res.setHeader("Retry-After","60");
    }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain cadeia)throws IOException,ServletException{
        String caminho=req.getServletPath();
        if(!caminho.startsWith("/api/")){cadeia.doFilter(req,res);return;}
        if(!autorizar(req.getRemoteAddr())){negar(res,429);return;}
        if(!simultaneas.tryAcquire()){negar(res,503);return;}
        boolean exportacao=caminho.equals("/api/relatorios/movimentacoes.csv")||caminho.equals("/api/relatorios/movimentacoes.xlsx");
        boolean reserva=false;
        try{
            if(exportacao){reserva=exportacoes.tryAcquire();if(!reserva){negar(res,503);return;}}
            res.setHeader("Cache-Control","no-store");
            boolean mutacao=Set.of("POST","PUT","PATCH","DELETE").contains(req.getMethod());
            if(!mutacao){cadeia.doFilter(req,res);return;}
            if(req.getContentLengthLong()>MAX_CORPO){negar(res,413);return;}
            String tipo=Optional.ofNullable(req.getContentType()).orElse("").split(";",2)[0].strip().toLowerCase(Locale.ROOT);
            if(caminho.equals("/api/autenticacao/login")){
                if(req.getQueryString()!=null){negar(res,400);return;}
                if(!tipo.equals("application/x-www-form-urlencoded")){negar(res,415);return;}
                if(req.getContentLengthLong()<0){negar(res,411);return;}
                if(req.getContentLengthLong()>16*1024){negar(res,413);return;}
                cadeia.doFilter(req,res);return;
            }
            byte[] corpo=req.getInputStream().readNBytes(MAX_CORPO+1);
            if(corpo.length>MAX_CORPO){negar(res,413);return;}
            if(corpo.length>0&&!tipo.equals("application/json")){negar(res,415);return;}
            cadeia.doFilter(new CorpoLimitado(req,corpo),res);
        }finally{if(reserva)exportacoes.release();simultaneas.release();}
    }
    private static final class CorpoLimitado extends HttpServletRequestWrapper{
        private final ByteArrayInputStream corpo;
        private final int tamanho;
        CorpoLimitado(HttpServletRequest req,byte[] bytes){super(req);corpo=new ByteArrayInputStream(bytes);tamanho=bytes.length;}
        @Override public int getContentLength(){return tamanho;}
        @Override public long getContentLengthLong(){return tamanho;}
        @Override public ServletInputStream getInputStream(){return new ServletInputStream(){
            @Override public int read(){return corpo.read();}
            @Override public int read(byte[] b,int off,int len){return corpo.read(b,off,len);}
            @Override public boolean isFinished(){return corpo.available()==0;}
            @Override public boolean isReady(){return true;}
            @Override public void setReadListener(ReadListener listener){throw new IllegalStateException("API síncrona");}
        };}
        @Override public BufferedReader getReader(){return new BufferedReader(new InputStreamReader(getInputStream(),StandardCharsets.UTF_8));}
    }
}
