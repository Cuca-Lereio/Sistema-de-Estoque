#!/bin/sh
set -eu

modo=$1
export CFLAGS='-O2 -fstack-protector-strong -fstack-clash-protection -fno-omit-frame-pointer -Wformat -Werror=format-security'
export CPPFLAGS='-D_FORTIFY_SOURCE=3'
export LDFLAGS='-Wl,-z,relro,-z,now,-z,noexecstack'
export PKG_CONFIG_PATH=/opt/xslt/lib/pkgconfig
# Mantém os binários reproduzíveis quanto a timestamps usados pelo empacotador.
export SOURCE_DATE_EPOCH=1794528000

baixar() {
    curl --fail --silent --show-error --location --retry 3 --output "$2" "$1"
    printf '%s  %s\n' "$3" "$2" | sha256sum --check
}

empacotar() {
    raiz=$1
    pacote=$2
    fonte=$3
    versao=$4
    deps=$5
    licenca=$6
    origem=$7
    mkdir -p "$raiz/DEBIAN" "$raiz/usr/share/doc/$pacote" /pacotes
    cp "$licenca" "$raiz/usr/share/doc/$pacote/copyright"
    printf '%s\n' "$origem" > "$raiz/usr/share/doc/$pacote/origem"
    cat > "$raiz/DEBIAN/control" <<EOF
Package: $pacote
Source: $fonte
Version: $versao
Architecture: $(dpkg --print-architecture)
Maintainer: Sistema de Estoque <manutencao@localhost.invalid>
Depends: $deps
Description: Componente do PostgreSQL recompilado para libxml2.so.16
EOF
    dpkg-deb --root-owner-group --build "$raiz" "/pacotes/$pacote.deb"
}

case "$modo" in
    xslt)
        url=https://download.gnome.org/sources/libxslt/1.1/libxslt-1.1.45.tar.xz
        sha=9acfe68419c4d06a45c550321b3212762d92f41465062ca4ea19e632ee5d216e
        baixar "$url" xslt.tar.xz "$sha"
        tar -xf xslt.tar.xz
        cd libxslt-1.1.45
        ./configure --prefix=/opt/xslt --without-python --disable-static
        make -j4
        make check
        make install
        mkdir -p /compilados-xslt/opt/xslt/lib
        cp -a /opt/xslt/lib/libxslt.so.1* /opt/xslt/lib/libexslt.so.0* /compilados-xslt/opt/xslt/lib/
        readelf -d /opt/xslt/lib/libxslt.so.1 | grep -F '[libxml2.so.16]'
        empacotar /compilados-xslt estoque-libxslt libxslt 1.1.45-1+estoque1 \
            'libc6, libxml2-16, libgcrypt20' Copyright "$url $sha"
        ;;
    postgres)
        url=https://ftp.postgresql.org/pub/source/v18.7/postgresql-18.7.tar.bz2
        sha=441dfae4280cae3e0425e5f876f80559fb0731c140f1aae22b3e5a54d0411bfd
        baixar "$url" postgres.tar.bz2 "$sha"
        tar -xf postgres.tar.bz2
        cd postgresql-18.7
        # O pacote PGDG e a imagem original usam esse socket e escutam na rede do Compose.
        grep -F '#define DEFAULT_PGSOCKET_DIR  "/tmp"' src/include/pg_config_manual.h >/dev/null ||
            grep -Eq '^#define[[:space:]]+DEFAULT_PGSOCKET_DIR[[:space:]]+"/tmp"' src/include/pg_config_manual.h
        sed -i '/^#define[[:space:]]\+DEFAULT_PGSOCKET_DIR[[:space:]]\+/s@"/tmp"@"/var/run/postgresql"@' src/include/pg_config_manual.h
        sed -i "s/^#listen_addresses = 'localhost'/listen_addresses = '*'/" src/backend/utils/misc/postgresql.conf.sample
        grep -F "listen_addresses = '*'" src/backend/utils/misc/postgresql.conf.sample
        ./configure --prefix=/opt/pg --with-includes=/opt/xslt/include --with-libraries=/opt/xslt/lib \
            --disable-rpath --enable-nls --with-ssl=openssl --with-libxml --with-libxslt \
            --with-system-tzdata=/usr/share/zoneinfo --with-uuid=e2fs --with-libnuma --with-liburing \
            --with-lz4 --with-zstd --with-gssapi --with-ldap --with-pam --with-systemd --with-selinux
        make -j4 world-bin
        make DESTDIR=/compilados-pg install-world-bin
        readelf -d /compilados-pg/opt/pg/bin/postgres | grep -F '[libxml2.so.16]'
        rm -rf /compilados-pg/opt/pg/include
        find /compilados-pg/opt/pg/lib -type f -name '*.a' -delete
        empacotar /compilados-pg estoque-postgresql-18 postgresql-18 18.7-1+estoque1 \
            'estoque-libxslt (= 1.1.45-1+estoque1), libc6, libxml2-16, libssl3t64, libreadline8t64, libicu76, liblz4-1, libzstd1, zlib1g, libnuma1, liburing2, libuuid1, libgssapi-krb5-2, libldap2, libpam0g, libsystemd0, libselinux1, tzdata' \
            COPYRIGHT "$url $sha"
        ;;
    *)
        exit 2
        ;;
esac
