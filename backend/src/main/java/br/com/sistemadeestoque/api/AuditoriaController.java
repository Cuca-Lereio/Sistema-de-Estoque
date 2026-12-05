package br.com.sistemadeestoque.api;

import br.com.sistemadeestoque.auditoria.AuditoriaServico;
import br.com.sistemadeestoque.seguranca.Identidade;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/auditoria")
public class AuditoriaController {
    private final AuditoriaServico auditoria;
    public AuditoriaController(AuditoriaServico auditoria){this.auditoria=auditoria;}
    @GetMapping
    public AuditoriaServico.Pagina listar(@AuthenticationPrincipal Identidade i,
        @RequestParam(required=false) AuditoriaServico.Entidade entidade,
        @RequestParam(required=false) AuditoriaServico.Acao acao,
        @RequestParam(defaultValue="") String autor,
        @RequestParam(defaultValue="0") long antesDe,
        @RequestParam(defaultValue="50") int limite){
        return auditoria.consultar(i,entidade,acao,autor,antesDe,limite);
    }
}
