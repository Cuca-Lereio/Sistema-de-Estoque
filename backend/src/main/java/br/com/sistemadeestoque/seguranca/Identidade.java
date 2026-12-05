package br.com.sistemadeestoque.seguranca;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.authority.AuthorityUtils;

public final class Identidade extends User {
    private final long id;
    private final long versao;
    private final String perfil;

    public Identidade(long id, String login, String hash, String perfil, boolean ativo, long versao) {
        super(login, hash, ativo, true, true, true, AuthorityUtils.createAuthorityList("ROLE_" + perfil));
        this.id = id;
        this.versao = versao;
        this.perfil = perfil;
    }

    public long id() { return id; }
    public long versao() { return versao; }
    public String perfil() { return perfil; }
}
