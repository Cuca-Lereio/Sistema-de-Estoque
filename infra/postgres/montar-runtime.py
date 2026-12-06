"""Monta o runtime com arquivos dos pacotes assinados já instalados no estágio Debian."""
from collections import defaultdict, deque
import os
from pathlib import Path
import re
import shutil
import subprocess

DESTINO = Path("/runtime")
PACOTES = (
    "base-files", "bash", "dash", "coreutils", "findutils", "grep",
    "gzip", "xz-utils", "zstd", "mawk", "locales", "libc-bin",
    "libnss-wrapper", "netbase", "openssl", "openssl-provider-legacy",
    "postgresql-18", "postgresql-client-18", "tzdata",
)
CAMINHOS = (
    "/bin", "/sbin", "/lib", "/var/run", "/etc/passwd", "/etc/group",
    "/etc/nsswitch.conf", "/etc/localtime", "/usr/bin/awk",
    "/usr/bin/mountpoint", "/usr/lib/locale/locale-archive",
    "/usr/local/bin/docker-entrypoint.sh", "/usr/local/bin/gosu",
    "/docker-entrypoint-initdb.d/10-papeis.sh", "/run/postgresql",
    "/var/lib/postgresql",
)


def executar(*argumentos):
    return subprocess.check_output(argumentos, text=True)


def caminho_canonico(caminho):
    return Path(os.path.realpath(caminho.parent)) / caminho.name


def carregar_pacotes():
    arquivos = defaultdict(list)
    donos = {}
    for linha in executar("dpkg-query", "-W", "-f=${binary:Package}\t${db:Status-Status}\n").splitlines():
        pacote, situacao = linha.split("\t")
        if situacao != "installed":
            continue
        for nome in executar("dpkg-query", "-L", pacote).splitlines():
            caminho = Path(nome)
            if not caminho.is_absolute() or caminho.is_dir() and not caminho.is_symlink():
                continue
            if os.path.lexists(caminho):
                arquivos[pacote.split(":")[0]].append(caminho)
                donos[caminho_canonico(caminho)] = pacote
    return arquivos, donos


def copiar(caminho):
    alvo = DESTINO / caminho.relative_to("/")
    if os.path.lexists(alvo):
        return
    if caminho.is_dir() and not caminho.is_symlink():
        alvo.mkdir(parents=True, exist_ok=True)
        shutil.copystat(caminho, alvo)
    else:
        alvo.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(caminho, alvo, follow_symlinks=False)
    info = caminho.lstat()
    os.chown(alvo, info.st_uid, info.st_gid, follow_symlinks=False)


def dependencias(caminho):
    with caminho.open("rb") as arquivo:
        if arquivo.read(4) != b"\x7fELF":
            return ()
    resultado = subprocess.run(("ldd", caminho), capture_output=True, text=True, check=False)
    saida = resultado.stdout + resultado.stderr
    if "not found" in saida or (resultado.returncode and "not a dynamic executable" not in saida):
        raise RuntimeError(f"Não foi possível resolver dependências de {caminho}: {saida}")
    return tuple(Path(p) for p in re.findall(r"(?:=>\s+|^\s*)(/[^\s]+)\s+\(", saida, re.M))


def montar():
    arquivos, donos = carregar_pacotes()
    fila = deque(Path(nome) for nome in CAMINHOS)
    if Path("/lib64").is_symlink():
        fila.append(Path("/lib64"))
    for pacote in PACOTES:
        fila.extend(arquivos[pacote])
    usados = defaultdict(set)
    visitados = set()
    while fila:
        caminho = caminho_canonico(fila.popleft())
        if caminho in visitados:
            continue
        visitados.add(caminho)
        copiar(caminho)
        if pacote := donos.get(caminho):
            usados[pacote].add(caminho)
        if caminho.is_symlink():
            destino = Path(os.readlink(caminho))
            dependente = caminho.parent / destino
            if dependente.exists():
                fila.append(dependente)
        elif caminho.is_file():
            fila.extend(dependencias(caminho))

    # Preserva versão e atribuição Debian dos arquivos distribuídos, inclusive pacotes parciais.
    dpkg = DESTINO / "var/lib/dpkg"
    (dpkg / "info").mkdir(parents=True)
    with (dpkg / "status").open("w", encoding="utf-8") as status:
        for pacote, caminhos in sorted(usados.items()):
            status.write(executar("dpkg-query", "-s", pacote).rstrip() + "\n\n")
            (dpkg / "info" / f"{pacote}.list").write_text(
                "".join(f"{caminho}\n" for caminho in sorted(caminhos)), encoding="utf-8"
            )
            copyright = Path("/usr/share/doc") / pacote.split(":")[0] / "copyright"
            if copyright.exists():
                licenca = DESTINO / copyright.relative_to("/")
                if not licenca.exists():
                    licenca.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copyfile(copyright, licenca)
    (DESTINO / "tmp").mkdir(mode=0o1777, exist_ok=True)
    (DESTINO / "tmp").chmod(0o1777)


if __name__ == "__main__":
    montar()
