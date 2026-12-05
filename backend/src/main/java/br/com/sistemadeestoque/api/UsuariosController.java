package br.com.sistemadeestoque.api;

import br.com.sistemadeestoque.seguranca.Identidade;
import br.com.sistemadeestoque.usuarios.Perfil;
import br.com.sistemadeestoque.usuarios.UsuariosServico;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/usuarios")
public class UsuariosController {
    private final UsuariosServico usuarios;
    public UsuariosController(UsuariosServico usuarios) { this.usuarios = usuarios; }

    public record Criacao(@NotBlank @Size(max=80) String login, @NotBlank @Size(max=150) String nome,
        @NotBlank @Size(min=12,max=72) String senha, @NotNull Perfil perfil) {}
    public record Alteracao(@NotNull Perfil perfil, @NotNull Boolean ativo) {}
    public record Senha(@NotBlank @Size(min=12,max=72) String senha) {}

    @GetMapping
    public List<UsuariosServico.Usuario> listar(@AuthenticationPrincipal Identidade admin,
            @RequestParam(defaultValue="0") long depoisDe, @RequestParam(defaultValue="50") int limite) {
        return usuarios.listar(admin, depoisDe, limite);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuariosServico.Usuario criar(@AuthenticationPrincipal Identidade admin, @Valid @RequestBody Criacao dados) {
        return usuarios.criar(admin, dados.login(), dados.nome(), dados.senha(), dados.perfil());
    }

    @PatchMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void alterar(@AuthenticationPrincipal Identidade admin, @PathVariable long id, @Valid @RequestBody Alteracao dados) {
        usuarios.alterar(admin, id, dados.perfil(), dados.ativo());
    }

    @PutMapping("/{id}/senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void senha(@AuthenticationPrincipal Identidade admin, @PathVariable long id, @Valid @RequestBody Senha dados) {
        usuarios.redefinirSenha(admin, id, dados.senha());
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public void duplicado() {}
}
