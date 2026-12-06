ARG LIBXML2_VERSAO=2.15.4+dfsg-1~bpo13+1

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

FROM preparado AS fontes-xml
ARG LIBXML2_VERSAO
WORKDIR /src
RUN printf '%s\n' 'deb http://deb.debian.org/debian trixie-backports main' > /etc/apt/sources.list.d/libxml2.list \
    && apt-get update \
    && apt-get install -y --no-install-recommends build-essential bison flex pkg-config curl ca-certificates gettext \
        "libxml2-dev=$LIBXML2_VERSAO" "libxml2-16=$LIBXML2_VERSAO" \
        libssl-dev libreadline-dev zlib1g-dev libicu-dev liblz4-dev libzstd-dev libnuma-dev liburing-dev \
        uuid-dev libkrb5-dev libldap2-dev libpam0g-dev libsystemd-dev libselinux1-dev libgcrypt20-dev
COPY --chmod=755 compilar-xml.sh /usr/local/bin/compilar-xml
RUN compilar-xml xslt
RUN compilar-xml postgres

FROM preparado AS recompilado
ARG LIBXML2_VERSAO
COPY --from=fontes-xml /pacotes/ /tmp/pacotes/
RUN printf '%s\n' 'deb http://deb.debian.org/debian trixie-backports main' > /etc/apt/sources.list.d/libxml2.list \
    && apt-get update \
    && apt-get -y --purge --no-install-recommends install "libxml2-16=$LIBXML2_VERSAO" \
        /tmp/pacotes/estoque-postgresql-18.deb /tmp/pacotes/estoque-libxslt.deb \
        postgresql-18- postgresql-client-18- libpq5- libxslt1.1- libxml2- \
    && printf '%s\n' /opt/pg/lib /opt/xslt/lib > /etc/ld.so.conf.d/estoque-postgres.conf \
    && ldconfig \
    && ldd /opt/pg/bin/postgres | grep -F 'libxml2.so.16' \
    && ldd "$(/opt/pg/bin/pg_config --pkglibdir)/pgxml.so" | grep -F '/opt/xslt/lib/libxslt.so.1' \
    && test -z "$(find /usr /opt -name 'libxml2.so.2*' -print -quit)" \
    && rm -rf /var/lib/apt/lists/* /tmp/pacotes

# Distribui somente o sistema de arquivos final, sem camadas com a ABI antiga.
FROM scratch
COPY --from=recompilado / /
ENV PATH=/opt/pg/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
    LANG=en_US.utf8 PG_MAJOR=18 PGDATA=/var/lib/postgresql/18/docker
VOLUME /var/lib/postgresql
EXPOSE 5432
STOPSIGNAL SIGINT
ENTRYPOINT ["docker-entrypoint.sh"]
CMD ["postgres"]
