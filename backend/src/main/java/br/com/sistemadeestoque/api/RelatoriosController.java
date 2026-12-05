package br.com.sistemadeestoque.api;

import br.com.sistemadeestoque.estoque.RelatoriosServico;
import br.com.sistemadeestoque.estoque.EstoqueServico;
import br.com.sistemadeestoque.seguranca.Identidade;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/relatorios")
public class RelatoriosController {
    private final RelatoriosServico relatorios;
    public RelatoriosController(RelatoriosServico relatorios){this.relatorios=relatorios;}
    @GetMapping
    public RelatoriosServico.Relatorio consultar(@AuthenticationPrincipal Identidade i,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate inicio,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fim,
        @RequestParam(required=false) Long produtoId,
        @RequestParam(required=false) EstoqueServico.Tipo tipo,
        @RequestParam(defaultValue="0") long antesDe,@RequestParam(defaultValue="50") int limite){
        return relatorios.consultar(i,new RelatoriosServico.Filtro(inicio,fim,produtoId,tipo),antesDe,limite);
    }
    @GetMapping("/movimentacoes.csv")
    public ResponseEntity<byte[]> exportar(@AuthenticationPrincipal Identidade i,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate inicio,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fim,
        @RequestParam(required=false) Long produtoId,
        @RequestParam(required=false) EstoqueServico.Tipo tipo){
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
          .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=movimentacoes.csv")
          .cacheControl(CacheControl.noStore())
          .body(relatorios.exportar(i,new RelatoriosServico.Filtro(inicio,fim,produtoId,tipo)));
    }

    @GetMapping("/movimentacoes.xlsx")
    public ResponseEntity<byte[]> exportarExcel(@AuthenticationPrincipal Identidade i,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate inicio,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fim,
        @RequestParam(required=false) Long produtoId,
        @RequestParam(required=false) EstoqueServico.Tipo tipo){
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
          .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=movimentacoes.xlsx")
          .cacheControl(CacheControl.noStore())
          .body(relatorios.exportarExcel(i,new RelatoriosServico.Filtro(inicio,fim,produtoId,tipo)));
    }
}
