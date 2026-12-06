FROM golang:1.27-bookworm@sha256:ce59b41415e2524ae99926fe1f37ce48ba8c194dcbd2a56a65436cdcefa2bd34 AS compilacao
WORKDIR /src
RUN git init && git fetch --depth=1 https://github.com/tianon/gosu.git 29b939aa5bd4dc588af765b8248f6e39150d2565 && git checkout --detach FETCH_HEAD \
    && go get golang.org/x/sys@v0.44.0 && go mod verify && CGO_ENABLED=0 go build -trimpath -ldflags="-s -w" -o /out/gosu .

FROM postgres:18-trixie@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328 AS preparado
# Mantém os utilitários de provisionamento requeridos pelos pacotes PGDG.
# GnuPG completo, o gerenciador systemd e o provedor LLVM de JIT ficam fora do runtime.
RUN apt-get update && apt-get -y upgrade --no-install-recommends \
    && dpkg --compare-versions "$(dpkg-query -W -f='${Version}' libssl3t64)" ge '3.5.10-1~deb13u1' \
    && apt-get -y --purge --no-install-recommends install \
        systemd-standalone-sysusers systemd-standalone-tmpfiles systemd- libsystemd-shared- \
        gnupg- gnupg-l10n- gpg- gpg-agent- gpgconf- gpgsm- dirmngr- pinentry-curses- \
        postgresql-18-jit- libllvm19- libgnutls30t64- \
    && apt-get check \
    && rm -rf /var/lib/apt/lists/*
COPY --from=compilacao /out/gosu /usr/local/bin/gosu
RUN gosu nobody true
COPY --chmod=755 10-papeis.sh /docker-entrypoint-initdb.d/10-papeis.sh

# A montagem mínima é uma variante de investigação.
FROM preparado AS recorte
RUN apt-get update && apt-get -y --no-install-recommends install python3
COPY montar-runtime.py /tmp/montar-runtime.py
RUN python3 /tmp/montar-runtime.py

FROM scratch AS contrato
ENV PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/usr/lib/postgresql/18/bin \
    LANG=en_US.utf8 PG_MAJOR=18 PGDATA=/var/lib/postgresql/18/docker
EXPOSE 5432
STOPSIGNAL SIGINT
ENTRYPOINT ["docker-entrypoint.sh"]
CMD ["postgres"]

FROM contrato AS candidato-minimo
COPY --from=recorte /runtime/ /
ENV PATH=/usr/lib/postgresql/18/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
VOLUME /var/lib/postgresql

FROM contrato AS distribuicao
COPY --from=preparado / /
VOLUME /var/lib/postgresql
