#!/usr/bin/env bash
# Instala ou atualiza o servidor do Corrida Certa numa VPS Ubuntu que já tem o
# Caddy rodando (a mesma da Ervo serve: usa outra porta e outro nome).
#
# Uso, como root, na VPS:
#   bash instalar.sh corrida.SEU-IP.sslip.io /tmp/corrida-certa.tgz [/tmp/banco.tgz]
#
# - o 1º argumento é o nome (HTTPS automático pelo Caddy);
# - o 2º é o código (git archive da pasta backend);
# - o 3º, opcional, é uma cópia do banco PGlite (.data) para começar com os postos.
set -euo pipefail

DOMINIO="${1:?informe o nome, ex.: corrida.1-2-3-4.sslip.io}"
CODIGO="${2:?informe o .tgz do código}"
BANCO="${3:-}"
PORTA=3100
PASTA=/opt/corrida-certa
USUARIO=corridacerta

[ "$(id -u)" = 0 ] || { echo "rode como root"; exit 1; }
command -v caddy >/dev/null || { echo "Caddy não encontrado"; exit 1; }
NODE_MAIOR=$(node -p 'process.versions.node.split(".")[0]' 2>/dev/null || echo 0)
[ "$NODE_MAIOR" -ge 22 ] || { echo "precisa de Node 22 ou mais novo (tem: $(node -v 2>/dev/null || echo nenhum))"; exit 1; }
if ss -ltn "( sport = :$PORTA )" | grep -q ":$PORTA"; then
  systemctl is-active --quiet corrida-certa || { echo "a porta $PORTA já está em uso por outro serviço"; exit 1; }
fi

id "$USUARIO" >/dev/null 2>&1 || useradd --system --home "$PASTA" --shell /usr/sbin/nologin "$USUARIO"
mkdir -p "$PASTA/backend/.data"

systemctl stop corrida-certa 2>/dev/null || true
# código novo por cima (o .env e o .data ficam)
tar -xzf "$CODIGO" -C "$PASTA/backend"
if [ -n "$BANCO" ] && [ ! -e "$PASTA/backend/.data/pg/PG_VERSION" ]; then
  tar -xzf "$BANCO" -C "$PASTA/backend/.data"
fi

cd "$PASTA/backend"
if [ ! -f .env ]; then
  # .env só para o dono; a máscara não pode vazar para o resto do script
  # (o arquivo do Caddy precisa ser legível pelo usuário caddy)
  touch .env && chmod 600 .env
  cat > .env <<ENV
NODE_ENV=production
DATABASE_URL=pglite:./.data/pg
APP_SECRET=$(openssl rand -hex 32)
PORT=$PORTA
HOST=127.0.0.1
TRUST_PROXY=127.0.0.1
ADMIN_PATH=/painel-$(openssl rand -hex 5)
COOKIE_SECURE=1
# preencha antes de publicar na Play Store (termos e privacidade)
LEGAL_RESPONSAVEL=
LEGAL_DOCUMENTO=
LEGAL_EMAIL=
ENV
fi

corepack enable >/dev/null 2>&1 || npm install -g pnpm >/dev/null
pnpm install --frozen-lockfile --prod=false
chown -R "$USUARIO:$USUARIO" "$PASTA"
chmod 600 .env

cp deploy/corrida-certa.service /etc/systemd/system/corrida-certa.service
systemctl daemon-reload
systemctl enable --now corrida-certa

# Caddy: um arquivo próprio em /etc/caddy/sites quando o Caddyfile já importa
# essa pasta (cada site no seu arquivo); senão acrescenta ao Caddyfile. Confere
# antes de recarregar e desfaz se não validar (os outros sites não caem).
BLOCO=$(sed -e "s/DOMINIO/$DOMINIO/" -e "s/PORTA/$PORTA/" deploy/Caddyfile.corrida-certa)
if grep -q "^import /etc/caddy/sites/" /etc/caddy/Caddyfile; then
  DESTINO=/etc/caddy/sites/corrida-certa.caddy
  [ -f "$DESTINO" ] && cp "$DESTINO" "/root/corrida-certa.caddy.antes.$(date +%Y%m%d%H%M%S)"
  printf '%s\n' "$BLOCO" > "$DESTINO"
  chmod 644 "$DESTINO"
  desfazer() { rm -f "$DESTINO"; }
else
  DESTINO=/etc/caddy/Caddyfile
  COPIA="/etc/caddy/Caddyfile.antes-corrida-certa.$(date +%Y%m%d%H%M%S)"
  cp "$DESTINO" "$COPIA"
  grep -q "^$DOMINIO {" "$DESTINO" || printf '\n%s\n' "$BLOCO" >> "$DESTINO"
  desfazer() { cp "$COPIA" "$DESTINO"; }
fi
if ! caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile; then
  desfazer
  echo "Caddy não validou: mudança desfeita, os outros sites seguem como estavam"
  exit 1
fi
systemctl reload caddy

for i in $(seq 1 30); do
  curl -fsS "http://127.0.0.1:$PORTA/termos" >/dev/null 2>&1 && break
  sleep 1
done
systemctl --no-pager --lines=5 status corrida-certa || true
echo "Pronto: https://$DOMINIO (painel: veja ADMIN_PATH em $PASTA/backend/.env)"
