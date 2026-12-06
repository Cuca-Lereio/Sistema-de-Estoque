package br.com.sistemadeestoque.api;

import br.com.sistemadeestoque.estoque.EstoqueServico;
import br.com.sistemadeestoque.seguranca.Identidade;
import java.math.BigDecimal;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class EstoqueController {
    private final EstoqueServico estoque;
    public EstoqueController(EstoqueServico estoque){this.estoque=estoque;}
    public record Cadastro(@NotBlank @Size(max=150) String nome) {}
    public record AlteracaoCadastro(@NotBlank @Size(max=150) String nome,@NotNull Boolean ativo) {}
    public record Produto(@NotBlank @Size(max=60) String sku,@NotBlank @Size(max=150) String nome,@NotNull Long categoriaId,
        Long fornecedorId,@NotNull @DecimalMin("0") @Digits(integer=12,fraction=2) BigDecimal custoUnitario,
        @NotNull @Min(0) @Max(1000000000) Integer estoqueMinimo) {}
    public record AlteracaoProduto(@NotBlank @Size(max=60) String sku,@NotBlank @Size(max=150) String nome,@NotNull Long categoriaId,
        Long fornecedorId,@NotNull @DecimalMin("0") @Digits(integer=12,fraction=2) BigDecimal custoUnitario,
        @NotNull @Min(0) @Max(1000000000) Integer estoqueMinimo,@NotNull Boolean ativo) {}
    public record Movimento(@NotNull UUID operacaoId,@NotNull @Positive Long produtoId,@NotNull EstoqueServico.Tipo tipo,
        @NotNull @Min(1) @Max(1000000000) Integer quantidade,@NotBlank @Size(max=500) String justificativa) {}
    @GetMapping("/categorias") public List<EstoqueServico.Cadastro> categorias(@AuthenticationPrincipal Identidade i,@RequestParam(defaultValue="0") long depoisDe,@RequestParam(defaultValue="50") int limite){return estoque.cadastros(i,false,depoisDe,limite);}
    @GetMapping("/fornecedores") public List<EstoqueServico.Cadastro> fornecedores(@AuthenticationPrincipal Identidade i,@RequestParam(defaultValue="0") long depoisDe,@RequestParam(defaultValue="50") int limite){return estoque.cadastros(i,true,depoisDe,limite);}
    @PostMapping("/categorias") @ResponseStatus(HttpStatus.CREATED) public EstoqueServico.Cadastro categoria(@AuthenticationPrincipal Identidade i,@Valid @RequestBody Cadastro d){return estoque.criarCadastro(i,false,d.nome());}
    @PostMapping("/fornecedores") @ResponseStatus(HttpStatus.CREATED) public EstoqueServico.Cadastro fornecedor(@AuthenticationPrincipal Identidade i,@Valid @RequestBody Cadastro d){return estoque.criarCadastro(i,true,d.nome());}
    @PutMapping("/categorias/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void categoria(@AuthenticationPrincipal Identidade i,@PathVariable long id,@Valid @RequestBody AlteracaoCadastro d){estoque.alterarCadastro(i,false,id,d.nome(),d.ativo());}
    @DeleteMapping("/categorias/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluirCategoria(@AuthenticationPrincipal Identidade i,@PathVariable long id) {
        estoque.excluirCategoria(i,id);
    }
    @PutMapping("/fornecedores/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void fornecedor(@AuthenticationPrincipal Identidade i,@PathVariable long id,@Valid @RequestBody AlteracaoCadastro d){estoque.alterarCadastro(i,true,id,d.nome(),d.ativo());}
    @GetMapping("/produtos") public List<Map<String,Object>> produtos(@AuthenticationPrincipal Identidade i,@RequestParam(defaultValue="0") long depoisDe,@RequestParam(defaultValue="50") int limite,@RequestParam(defaultValue="") String busca){return estoque.produtos(i,depoisDe,limite,busca);}
    @PostMapping("/produtos") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> produto(@AuthenticationPrincipal Identidade i,@Valid @RequestBody Produto d){return estoque.criarProduto(i,d.sku(),d.nome(),d.categoriaId(),d.fornecedorId(),d.custoUnitario(),d.estoqueMinimo());}
    @PutMapping("/produtos/{id}") public Map<String,Object> produto(@AuthenticationPrincipal Identidade i,@PathVariable long id,@Valid @RequestBody AlteracaoProduto d){return estoque.alterarProduto(i,id,d.sku(),d.nome(),d.categoriaId(),d.fornecedorId(),d.custoUnitario(),d.estoqueMinimo(),d.ativo());}
    @GetMapping("/movimentacoes") public List<EstoqueServico.Movimento> movimentos(@AuthenticationPrincipal Identidade i,@RequestParam(defaultValue="0") long antesDe,@RequestParam(defaultValue="50") int limite){return estoque.movimentos(i,antesDe,limite);}
    @PostMapping("/movimentacoes") @ResponseStatus(HttpStatus.CREATED) public EstoqueServico.Movimento movimento(@AuthenticationPrincipal Identidade i,@Valid @RequestBody Movimento d){return estoque.movimentar(i,d.operacaoId(),d.produtoId(),d.tipo(),d.quantidade(),d.justificativa());}
    @GetMapping("/painel") public Map<String,Object> painel(@AuthenticationPrincipal Identidade i){return estoque.painel(i);}
    @ExceptionHandler(EstoqueServico.SaldoInsuficiente.class) @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String,Object> saldoInsuficiente(EstoqueServico.SaldoInsuficiente e){
        return Map.of("codigo","SALDO_INSUFICIENTE","saldoDisponivel",e.saldo());
    }
    @ExceptionHandler(EstoqueServico.CategoriaVinculada.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String,String> categoriaVinculada() {
        return Map.of("codigo","CATEGORIA_VINCULADA");
    }
    @ExceptionHandler(DataIntegrityViolationException.class) @ResponseStatus(HttpStatus.CONFLICT) public void conflito(){}
}
