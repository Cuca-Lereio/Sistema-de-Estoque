package br.com.sistemadeestoque.seguranca;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import br.com.sistemadeestoque.usuarios.UsuariosServico;

class LimitesSegurancaTest {
    @Test void limitaApiPorIpSemConfiarEmCabecalho() throws Exception{
        var filtro=new LimitesApi();
        for(int n=0;n<601;n++){
            var req=new MockHttpServletRequest("GET","/api/saude");
            req.setServletPath("/api/saude");req.setRemoteAddr("127.0.0.1");req.addHeader("X-Forwarded-For","10.0.0."+n);
            var res=new MockHttpServletResponse();
            var passou=new AtomicBoolean();
            filtro.doFilter(req,res,(r,s)->passou.set(true));
            assertThat(passou.get()).isEqualTo(n<600);
            assertThat(res.getStatus()).isEqualTo(n<600?200:429);
        }
    }
    @Test void sessaoAbsolutaExpiraMesmoComContaValida() throws Exception{
        var usuarios=mock(UsuariosServico.class);
        var i=new Identidade(1,"teste","hash","OPERADOR",true,0);
        when(usuarios.sessaoValida(i)).thenReturn(true);
        var filtro=new VerificarSessao(usuarios);
        try{
            for(boolean expirado:new boolean[]{false,true}){
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(i,null,i.getAuthorities()));
                var req=new MockHttpServletRequest("GET","/api/autenticacao/eu");
                req.getSession().setAttribute("estoque.loginEm",System.currentTimeMillis()-(expirado?9L:1L)*60*60*1000);
                var res=new MockHttpServletResponse();var passou=new AtomicBoolean();
                filtro.doFilter(req,res,(r,s)->passou.set(true));
                assertThat(passou.get()).isEqualTo(!expirado);
                assertThat(res.getStatus()).isEqualTo(expirado?401:200);
            }
        }finally{SecurityContextHolder.clearContext();}
    }
}
