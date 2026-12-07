// Painel de administração do Corrida Certa: painel, contas, erros do app, moderação, administradores e registro.
'use strict';

// ---------- utilidades ----------
function h(tag, attrs = {}, ...filhos) {
  const [nome, ...classes] = tag.split('.');
  const el = document.createElement(nome || 'div');
  if (classes.length) el.className = classes.join(' ');
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v == null || v === false) continue;
    if (k === 'texto') el.textContent = v;
    else if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2), v);
    else if (k === 'value') el.value = v;
    else if (k === 'checked' || k === 'disabled') el[k] = !!v;
    else el.setAttribute(k, v === true ? '' : v);
  }
  for (const f of filhos.flat(Infinity)) if (f != null && f !== false) el.append(f instanceof Node ? f : document.createTextNode(String(f)));
  return el;
}
const raiz = document.getElementById('adm');
const BASE = location.pathname.replace(/\/+$/, '');
const dataHora = (t) => (t ? new Date(t).toLocaleString('pt-BR', { day: '2-digit', month: '2-digit', year: '2-digit', hour: '2-digit', minute: '2-digit' }) : '—');
const data = (t) => (t ? new Date(t).toLocaleDateString('pt-BR') : '—');
const ha = (t) => {
  if (!t) return 'nunca';
  const min = Math.round((Date.now() - new Date(t).getTime()) / 60000);
  if (min < 60) return `há ${Math.max(1, min)} min`;
  if (min < 1440) return `há ${Math.round(min / 60)} h`;
  return `há ${Math.round(min / 1440)} d`;
};
const n = (v) => Number(v || 0).toLocaleString('pt-BR');
const moeda = (v) => Number(v || 0).toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });

function aviso(texto, tipo = '') {
  const el = h(`div.aviso${tipo ? `.${tipo}` : ''}`, { role: 'status', texto });
  document.getElementById('avisos').append(el);
  setTimeout(() => el.remove(), 4500);
}

async function api(metodo, url, corpo) {
  const r = await fetch(`${BASE}/api${url}`, {
    method: metodo,
    credentials: 'same-origin',
    headers: { 'X-Painel': '1', ...(corpo ? { 'Content-Type': 'application/json' } : {}) },
    body: corpo ? JSON.stringify(corpo) : undefined,
  });
  const dados = await r.json().catch(() => ({}));
  if (r.status === 401 && dados.login) { telaLogin(); throw new Error(dados.message); }
  if (r.status === 403 && dados.trocarSenha) { telaTrocarSenha(); throw new Error(dados.message); }
  if (r.status === 403 && dados.configurar2fa) { telaConfigurar2fa(); throw new Error(dados.message); }
  if (!r.ok) { const e = new Error(dados.message || 'Algo deu errado.'); e.dados = dados; throw e; }
  return dados;
}

function abrirModal(titulo, conteudo) {
  const fundo = h('div.modal-fundo');
  const fechar = () => { fundo.remove(); document.removeEventListener('keydown', esc); };
  const esc = (e) => { if (e.key === 'Escape') fechar(); };
  fundo.append(h('div.modal', { role: 'dialog', 'aria-modal': 'true', 'aria-label': titulo },
    h('header', {}, h('h2', { texto: titulo }), h('button.btn', { type: 'button', onclick: fechar, texto: 'Fechar' })),
    conteudo));
  fundo.addEventListener('click', (e) => { if (e.target === fundo) fechar(); });
  document.addEventListener('keydown', esc);
  document.body.append(fundo);
  fundo.querySelector('input, textarea, button')?.focus();
  return fechar;
}

function confirmar(titulo, texto, rotulo, acao, { digitar = null } = {}) {
  const campo = digitar ? h('input', { type: 'text', 'aria-label': 'Confirmação', autocomplete: 'off' }) : null;
  const erro = h('p.erro-txt');
  const botao = h('button.btn.perigo', { type: 'button', texto: rotulo });
  const fechar = abrirModal(titulo, h('div', { class: 'caixa' },
    h('p', { texto }),
    digitar ? h('label.campo', {}, `Digite ${digitar} para confirmar`, campo) : null,
    erro,
    h('div.acoes', {}, botao)));
  botao.addEventListener('click', async () => {
    if (digitar && campo.value.trim().toLowerCase() !== digitar.toLowerCase()) { erro.textContent = 'O texto não confere.'; return; }
    botao.disabled = true;
    try { await acao(campo?.value.trim()); fechar(); } catch (e) { erro.textContent = e.message; botao.disabled = false; }
  });
}

// ---------- login, senha e 2FA ----------
function telaLogin(pedirCodigo = false, email = '') {
  const campoEmail = h('input', { type: 'email', autocomplete: 'username', required: true, value: email });
  const campoSenha = h('input', { type: 'password', autocomplete: 'current-password', required: true });
  const campoCodigo = h('input', { type: 'text', inputmode: 'numeric', autocomplete: 'one-time-code', maxlength: '6' });
  const erro = h('p.erro-txt', { role: 'alert' });
  const form = h('form.cartao-login', {},
    h('span.sobrelinha', { texto: 'Corrida Certa · administração' }),
    h('h1.display', {}, 'Entrar', h('span.ponto', { texto: '.' })),
    h('label.campo', {}, 'E-mail', campoEmail),
    h('label.campo', {}, 'Senha', campoSenha),
    pedirCodigo ? h('label.campo', {}, 'Código do aplicativo de autenticação', campoCodigo) : null,
    erro,
    h('button.btn.primario', { type: 'submit', texto: 'Entrar' }));
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    erro.textContent = '';
    try {
      await api('POST', '/login', { email: campoEmail.value, senha: campoSenha.value, codigo: pedirCodigo ? campoCodigo.value : null });
      iniciar();
    } catch (err) {
      if (err.dados?.pedirCodigo && !pedirCodigo) { telaLogin(true, campoEmail.value); return; }
      erro.textContent = err.message;
    }
  });
  raiz.replaceChildren(h('main.login', {}, form));
  (pedirCodigo ? campoCodigo : campoEmail).focus();
  if (pedirCodigo) campoSenha.value = '';
}

function telaTrocarSenha() {
  const atual = h('input', { type: 'password', autocomplete: 'current-password' });
  const nova = h('input', { type: 'password', autocomplete: 'new-password', minlength: '12' });
  const erro = h('p.erro-txt', { role: 'alert' });
  const form = h('form.cartao-login', {},
    h('span.sobrelinha', { texto: 'Primeiro acesso' }),
    h('h1.display', {}, 'Troque a senha', h('span.ponto', { texto: '.' })),
    h('p.suave', { texto: 'A senha provisória vale só para entrar. Escolha uma com 12 caracteres ou mais.' }),
    h('label.campo', {}, 'Senha provisória', atual),
    h('label.campo', {}, 'Senha nova', nova),
    erro,
    h('button.btn.primario', { type: 'submit', texto: 'Salvar senha' }));
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    try { await api('POST', '/senha', { atual: atual.value, nova: nova.value }); aviso('Senha trocada.'); iniciar(); } catch (err) { erro.textContent = err.message; }
  });
  raiz.replaceChildren(h('main.login', {}, form));
  atual.focus();
}

async function telaConfigurar2fa() {
  let dados;
  try { dados = await api('GET', '/2fa/novo'); } catch (e) { if (!e.dados) aviso(e.message, 'erro'); return; }
  const codigo = h('input', { type: 'text', inputmode: 'numeric', autocomplete: 'one-time-code', maxlength: '6' });
  const erro = h('p.erro-txt', { role: 'alert' });
  const form = h('form.cartao-login', {},
    h('span.sobrelinha', { texto: 'Verificação em duas etapas' }),
    h('h1.display', {}, 'Ligue o código', h('span.ponto', { texto: '.' })),
    h('p.suave', { texto: 'No Google Authenticator, Authy ou 1Password, adicione uma conta digitando esta chave (ou abra o link no celular):' }),
    h('p.segredo', { texto: dados.segredo.replace(/(.{4})/g, '$1 ').trim() }),
    h('a', { href: dados.link, texto: 'Abrir no aplicativo de códigos' }),
    h('label.campo', {}, 'Código de 6 dígitos que apareceu', codigo),
    erro,
    h('button.btn.primario', { type: 'submit', texto: 'Ligar e entrar' }));
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    try { await api('POST', '/2fa', { segredo: dados.segredo, codigo: codigo.value }); aviso('Verificação em duas etapas ligada.'); iniciar(); } catch (err) { erro.textContent = err.message; }
  });
  raiz.replaceChildren(h('main.login', {}, form));
  codigo.focus();
}

// ---------- casca ----------
const SECOES = [['painel', 'Painel'], ['contas', 'Contas'], ['erros', 'Erros do app'], ['moderacao', 'Moderação'], ['admins', 'Administradores'], ['registro', 'Registro']];
let eu = null;
let alvo = null;

async function iniciar() {
  try { eu = (await api('GET', '/eu')).admin; } catch { return; }
  if (eu.trocarSenha) return telaTrocarSenha();
  if (!eu.tem2fa && eu.exige2fa !== false) return telaConfigurar2fa();
  const nav = h('nav.nav', { 'aria-label': 'Seções' }, SECOES.map(([id, rotulo]) => h('a', { href: `#${id}`, 'data-secao': id }, rotulo, id === 'erros' ? h('span.selo', { hidden: true }) : null)));
  alvo = h('main.conteudo', { tabindex: '-1' });
  raiz.replaceChildren(
    h('header.topo', {},
      h('div.marca', {}, 'Corrida Certa', h('span', { texto: 'Admin' })),
      h('span.quem', { texto: eu.nome }),
      h('button.btn', { type: 'button', texto: 'Sair', onclick: async () => { await api('POST', '/sair').catch(() => {}); telaLogin(); } })),
    nav, alvo);
  window.onhashchange = rota;
  rota();
}

async function rota() {
  const [secao = 'painel', id] = location.hash.slice(1).split('/');
  for (const a of document.querySelectorAll('.nav a')) a.classList.toggle('ativo', a.dataset.secao === secao);
  alvo.replaceChildren(h('p.vazio', { texto: 'Carregando…' }));
  try {
    if (secao === 'contas' && id) await telaConta(id);
    else if (secao === 'contas') await telaContas();
    else if (secao === 'erros' && id) await telaErro(Number(id));
    else if (secao === 'erros') await telaErros();
    else if (secao === 'moderacao') await telaModeracao();
    else if (secao === 'admins') await telaAdmins();
    else if (secao === 'registro') await telaRegistro();
    else await telaPainel();
  } catch (e) {
    if (alvo.isConnected) alvo.replaceChildren(h('p.erro-txt', { texto: e.message }));
  }
  alvo.focus({ preventScroll: true });
}

const cabecalho = (titulo, subtitulo, ...extra) => h('div.cabeca', {}, h('div', {}, h('h1.display', { texto: titulo }), subtitulo ? h('p', { texto: subtitulo }) : null), h('div.acoes', {}, extra));
const kpi = (rotulo, valor, detalhe, alerta = false) => h(`div.kpi${alerta ? '.alerta' : ''}`, {}, h('small', { texto: rotulo }), h('strong', { texto: valor }), detalhe ? h('small', { texto: detalhe }) : null);

function barras(serie, classe = '') {
  const dias = [];
  for (let i = 29; i >= 0; i--) { const d = new Date(Date.now() - i * 86400000); dias.push(d.toLocaleDateString('sv-SE', { timeZone: 'America/Sao_Paulo' })); }
  const mapa = new Map(serie.map((s) => [s.dia, s.n]));
  const max = Math.max(1, ...dias.map((d) => mapa.get(d) || 0));
  const caixa = h(`div.barras${classe ? `.${classe}` : ''}`, { role: 'img', 'aria-label': `${serie.reduce((s, x) => s + x.n, 0)} nos últimos 30 dias` });
  for (const d of dias) {
    const v = mapa.get(d) || 0;
    const b = h('div', { title: `${d.slice(8, 10)}/${d.slice(5, 7)}: ${v}` });
    b.style.height = `${(v / max) * 100}%`;
    caixa.append(b);
  }
  return caixa;
}

function atualizarSeloErros(qtd) {
  const selo = document.querySelector('.nav a[data-secao=erros] .selo');
  if (!selo) return;
  selo.hidden = !qtd;
  selo.textContent = qtd > 99 ? '99+' : String(qtd);
}

// ---------- painel ----------
async function telaPainel() {
  const d = await api('GET', '/painel');
  const t = d.totais;
  atualizarSeloErros(t.errosAbertos);
  alvo.replaceChildren(
    cabecalho('Painel', `${n(t.contas)} contas · ${n(t.ativas7)} ativas nos últimos 7 dias`),
    h('div.kpis', {},
      kpi('Contas', n(t.contas), `+${n(t.novas7)} em 7 dias · +${n(t.novas30)} em 30`),
      kpi('Ativas (7 dias)', n(t.ativas7), `${n(t.anonimos)} usos sem conta`),
      kpi('Pro', n(t.pro), `${n(t.proCortesia)} por cortesia`),
      kpi('Receita líquida/mês', moeda(d.receita.liquidoPorMes), `${n(d.receita.pagantes)} pagantes · ${n(d.receita.emTeste)} em teste · já sem os 15% da Play`),
      kpi('Corridas (7 dias)', n(t.corridas7), 'registradas no extrato'),
      kpi('Preços (7 dias)', n(t.precos7), 'informados pela comunidade'),
      kpi('Denúncias', n(t.denuncias), 'avaliações esperando moderação', t.denuncias > 0),
      kpi('Erros abertos', n(t.errosAbertos), `${n(t.erros24)} ${t.erros24 === 1 ? "ocorrência" : "ocorrências"} e ${n(t.crashes24)} ${t.crashes24 === 1 ? "crash" : "crashes"} em 24 h`, t.crashes24 > 0),
      kpi('Bloqueadas', n(t.bloqueadas), 'contas')),
    h('div.grade', {},
      h('section.caixa', {}, h('h2', { texto: 'Contas novas · 30 dias' }), barras(d.novasPorDia)),
      h('section.caixa', {}, h('h2', { texto: 'Erros do app · 30 dias' }), barras(d.errosPorDia, 'erros')),
      h('section.caixa', {}, h('h2', { texto: 'Mais recentes' }),
        d.recentes.length ? h('table', {}, h('tbody', {}, d.recentes.map((c) =>
          h('tr.clicavel', { onclick: () => { location.hash = `contas/${c.id}`; } }, h('td', {}, c.name || '—', h('small', { texto: c.email })), h('td.num-col', { texto: data(c.created_at) })))))
          : h('p.vazio', { texto: 'Nenhuma conta ainda.' }))));
}

// ---------- contas ----------
const estadoContas = { busca: '', filtro: 'todas' };
function etiquetasConta(c) {
  const pro = c.pro_until && new Date(c.pro_until) > new Date();
  return [
    pro ? h('span.etiqueta.pro', { texto: c.pro_source === 'cortesia' ? 'Pro · cortesia' : 'Pro' }) : null,
    c.banned ? h('span.etiqueta.ruim', { texto: 'bloqueada' }) : null,
    !c.email ? h('span.etiqueta', { texto: 'sem conta' }) : null,
  ];
}

async function telaContas() {
  const busca = h('input', { type: 'search', placeholder: 'Buscar por e-mail, nome ou id…', value: estadoContas.busca, 'aria-label': 'Buscar contas' });
  const lista = h('div.tabela-rolagem');
  const filtros = h('div', { role: 'radiogroup', 'aria-label': 'Filtro', class: 'acoes' });
  const carregar = async () => {
    const q = new URLSearchParams({ filtro: estadoContas.filtro, ...(estadoContas.busca ? { busca: estadoContas.busca } : {}) });
    const { contas } = await api('GET', `/contas?${q}`);
    lista.replaceChildren(contas.length
      ? h('table', {},
        h('thead', {}, h('tr', {}, ['Conta', 'Situação', 'Criada', 'Último acesso', 'Corridas', 'Preços', 'Avaliações'].map((t, i) => h(`th${i >= 4 ? '.num-col' : ''}`, { texto: t })))),
        h('tbody', {}, contas.map((c) => h('tr.clicavel', { onclick: () => { location.hash = `contas/${c.id}`; } },
          h('td', {}, c.name || c.email || 'Sem conta', h('small', { texto: c.email && c.name ? c.email : c.id })),
          h('td', {}, etiquetasConta(c)),
          h('td', { texto: data(c.created_at) }),
          h('td', { texto: ha(c.last_seen_at) }),
          h('td.num-col', { texto: n(c.corridas) }),
          h('td.num-col', { texto: n(c.contribuicoes) }),
          h('td.num-col', { texto: n(c.avaliacoes) })))))
      : h('p.vazio', { texto: 'Nenhuma conta neste filtro.' }));
  };
  const desenharFiltros = () => filtros.replaceChildren(...[['todas', 'Todas'], ['ativas', 'Ativas 7 dias'], ['pro', 'Pro'], ['bloqueadas', 'Bloqueadas'], ['anonimas', 'Sem conta']].map(([k, t]) =>
    h('button.pilula', { type: 'button', role: 'radio', 'aria-checked': String(estadoContas.filtro === k), texto: t, onclick: () => { estadoContas.filtro = k; desenharFiltros(); carregar(); } })));
  let espera;
  busca.addEventListener('input', () => { clearTimeout(espera); espera = setTimeout(() => { estadoContas.busca = busca.value.trim(); carregar(); }, 300); });
  desenharFiltros();
  alvo.replaceChildren(cabecalho('Contas', 'Quem usa o app. Só dados da conta e contagens: valores de corrida e custo do veículo ficam fora do painel.'), h('div.filtros', {}, busca, filtros), lista);
  await carregar();
}

async function telaConta(id) {
  const { conta: c } = await api('GET', `/contas/${id}`);
  const recarregar = () => telaConta(id);
  const pro = c.pro_until && new Date(c.pro_until) > new Date();
  const cortesia = c.cortesia_until && new Date(c.cortesia_until) > new Date();
  const nota = h('textarea', { 'aria-label': 'Anotação interna', value: c.admin_note || '' });
  const darPro = () => {
    const dias = h('input', { type: 'number', min: '1', max: '3660', value: '30' });
    const erro = h('p.erro-txt');
    const fechar = abrirModal('Dar Pro por cortesia', h('div.caixa', {},
      h('p.suave', { texto: pro ? `Soma ao Pro atual (vai até ${data(c.pro_until)}).` : 'Começa hoje.' }),
      h('label.campo', {}, 'Dias', dias), erro,
      h('div.acoes', {}, [7, 30, 90, 365].map((d) => h('button.pilula', { type: 'button', texto: `${d} dias`, onclick: () => { dias.value = d; } }))),
      h('button.btn.primario', { type: 'button', texto: 'Dar Pro', onclick: async () => {
        try { await api('POST', `/contas/${id}/pro`, { dias: Number(dias.value) }); fechar(); aviso('Pro liberado.'); recarregar(); } catch (e) { erro.textContent = e.message; }
      } })));
  };
  alvo.replaceChildren(
    h('a.voltar', { href: '#contas', texto: '← Contas' }),
    cabecalho(c.name || c.email || 'Conta sem e-mail', c.email && c.name ? c.email : null, ...etiquetasConta(c)),
    h('div.grade', {},
      h('section.caixa', {}, h('h2', { texto: 'Conta' }), h('dl.dados', {},
        h('dt', { texto: 'Id' }), h('dd', { texto: c.id }),
        h('dt', { texto: 'E-mail' }), h('dd', { texto: c.email || '— (uso sem conta)' }),
        h('dt', { texto: 'Criada' }), h('dd', { texto: dataHora(c.created_at) }),
        h('dt', { texto: 'Último acesso' }), h('dd', { texto: `${dataHora(c.last_seen_at)} (${ha(c.last_seen_at)})` }),
        h('dt', { texto: 'Pontos' }), h('dd', { texto: n(c.reputation) }),
        h('dt', { texto: 'Pro' }), h('dd', { texto: pro ? `até ${data(c.pro_until)} (${c.pro_source === 'cortesia' ? 'cortesia' : 'assinatura'})${cortesia && c.pro_source !== 'cortesia' ? ` · cortesia até ${data(c.cortesia_until)}` : ''}` : 'não' }))),
      h('section.caixa', {}, h('h2', { texto: 'Uso' }), h('dl.dados', {},
        h('dt', { texto: 'Corridas' }), h('dd', { texto: `${n(c.corridas)} no total · ${n(c.corridas30)} em 30 dias` }),
        h('dt', { texto: 'Última corrida' }), h('dd', { texto: dataHora(c.ultima_corrida) }),
        h('dt', { texto: 'Preços informados' }), h('dd', { texto: n(c.contribuicoes) }),
        h('dt', { texto: 'Avaliações' }), h('dd', { texto: n(c.avaliacoes) }),
        h('dt', { texto: 'Erros enviados' }), h('dd', { texto: n(c.erros) }))),
      h('section.caixa', {}, h('h2', { texto: 'Ações' }),
        h('div.acoes', {},
          h('button.btn', { type: 'button', texto: pro ? 'Somar dias de Pro' : 'Dar Pro (cortesia)', onclick: darPro }),
          cortesia ? h('button.btn', { type: 'button', texto: 'Tirar Pro', onclick: () => confirmar('Tirar o Pro', 'A cortesia acaba agora (a assinatura da Play, se houver, continua). Nenhum dado é apagado.', 'Tirar Pro', async () => { await api('POST', `/contas/${id}/pro`, { dias: 0 }); recarregar(); }) }) : null,
          c.email ? h('button.btn', { type: 'button', texto: 'Mandar código de senha', onclick: () => confirmar('Recuperar senha', `Manda um código de 6 dígitos para ${c.email} (vale 15 min).`, 'Mandar código', async () => { await api('POST', `/contas/${id}/redefinir`); aviso('Código enviado.'); }) }) : null,
          c.banned
            ? h('button.btn', { type: 'button', texto: 'Desbloquear', onclick: async () => { await api('POST', `/contas/${id}/bloqueio`, { bloquear: false }); recarregar(); } })
            : h('button.btn.perigo', { type: 'button', texto: 'Bloquear', onclick: () => confirmar('Bloquear conta', 'A pessoa sai do app em todos os celulares e não consegue entrar. Os dados ficam.', 'Bloquear', async () => { await api('POST', `/contas/${id}/bloqueio`, { bloquear: true }); recarregar(); }) }),
          h('button.btn.perigo', { type: 'button', texto: 'Excluir conta', onclick: () => confirmar('Excluir conta', 'Apaga e-mail, senha, nome, foto, veículo, corridas, erros enviados e assinaturas, e bloqueia. Preços e avaliações ficam, sem nome. Não dá para desfazer.', 'Excluir', async (conf) => { await api('POST', `/contas/${id}/excluir`, { confirmacao: conf }); aviso('Conta excluída.'); location.hash = 'contas'; }, { digitar: c.email || c.id }) }))),
      h('section.caixa', {}, h('h2', { texto: 'Anotação interna' }), h('p.pequeno', { texto: 'Só aparece aqui no painel.' }), nota,
        h('div.acoes', {}, h('button.btn', { type: 'button', texto: 'Salvar anotação', onclick: async () => { await api('POST', `/contas/${id}/nota`, { nota: nota.value }); aviso('Anotação salva.'); } }))),
      h('section.caixa', {}, h('h2', { texto: 'Histórico no painel' }),
        c.registro.length ? h('table', {}, h('tbody', {}, c.registro.map((r) => h('tr', {}, h('td', {}, r.action.replaceAll('_', ' '), h('small', { texto: r.details || '' })), h('td', {}, r.admin_name || '—', h('small', { texto: dataHora(r.created_at) }))))))
          : h('p.vazio', { texto: 'Nada feito nesta conta ainda.' }))));
}

// ---------- erros do app ----------
const estadoErros = { situacao: 'abertos', busca: '' };
async function telaErros() {
  const lista = h('div.tabela-rolagem');
  const filtros = h('div', { role: 'radiogroup', 'aria-label': 'Situação', class: 'acoes' });
  const busca = h('input', { type: 'search', placeholder: 'Buscar por exceção, mensagem ou tela…', value: estadoErros.busca, 'aria-label': 'Buscar erros' });
  const carregar = async () => {
    const q = new URLSearchParams({ situacao: estadoErros.situacao, ...(estadoErros.busca ? { busca: estadoErros.busca } : {}) });
    const { erros } = await api('GET', `/erros?${q}`);
    if (estadoErros.situacao === 'abertos' && !estadoErros.busca) atualizarSeloErros(erros.length);
    lista.replaceChildren(erros.length
      ? h('table', {},
        h('thead', {}, h('tr', {}, ['Erro', 'Tela', 'Versão', 'Ocorrências', 'Pessoas', 'Última vez'].map((t, i) => h(`th${i === 3 || i === 4 ? '.num-col' : ''}`, { texto: t })))),
        h('tbody', {}, erros.map((e) => h('tr.clicavel', { onclick: () => { location.hash = `erros/${e.ultimo_id}`; } },
          h('td', {}, h('b', { texto: e.exception.split('.').pop() }), ' ', e.crash ? h('span.etiqueta.ruim', { texto: 'crash' }) : null, e.resolvido ? h('span.etiqueta.bom', { texto: 'resolvido' }) : null, e.tem_print ? h('span.etiqueta', { texto: 'com print' }) : null, h('small', { texto: e.message || e.exception })),
          h('td', { texto: e.screen || '—' }),
          h('td', { texto: e.versao || '—' }),
          h('td.num-col', { texto: n(e.ocorrencias) }),
          h('td.num-col', { texto: n(e.pessoas) }),
          h('td', {}, ha(e.ultima), h('small', { texto: `desde ${data(e.primeira)}` }))))))
      : h('p.vazio', { texto: estadoErros.situacao === 'abertos' ? 'Nenhum erro aberto. Tudo certo por aqui.' : 'Nenhum erro neste filtro.' }));
  };
  const desenharFiltros = () => filtros.replaceChildren(...[['abertos', 'Abertos'], ['resolvidos', 'Resolvidos'], ['todos', 'Todos']].map(([k, t]) =>
    h('button.pilula', { type: 'button', role: 'radio', 'aria-checked': String(estadoErros.situacao === k), texto: t, onclick: () => { estadoErros.situacao = k; desenharFiltros(); carregar(); } })));
  let espera;
  busca.addEventListener('input', () => { clearTimeout(espera); espera = setTimeout(() => { estadoErros.busca = busca.value.trim(); carregar(); }, 300); });
  desenharFiltros();
  alvo.replaceChildren(cabecalho('Erros do app', 'Crashes e erros inesperados que o app mandou sozinho, agrupados pelo mesmo ponto do código. Ficam 90 dias.'), h('div.filtros', {}, busca, filtros), lista);
  await carregar();
}

async function telaErro(id) {
  const { erro: e } = await api('GET', `/erros/${id}`);
  const recarregar = () => telaErro(id);
  const resolvido = !!e.resolved_at;
  const print = e.tem_print ? h('img.print', { alt: `Print da tela ${e.screen || ''} quando o erro aconteceu`, src: `${BASE}/api/erros/${id}/print` }) : h('p.vazio', { texto: 'Sem print (erro em segundo plano ou print desligado no app).' });
  alvo.replaceChildren(
    h('a.voltar', { href: '#erros', texto: '← Erros do app' }),
    cabecalho(e.exception.split('.').pop(), e.message || e.exception,
      e.kind === 'crash' ? h('span.etiqueta.ruim', { texto: 'crash' }) : h('span.etiqueta', { texto: 'erro' }),
      h('button.btn', { type: 'button', texto: resolvido ? 'Reabrir' : 'Marcar como resolvido', onclick: async () => { await api('POST', `/erros/grupo/${e.fingerprint}/resolver`, { resolvido: !resolvido }); aviso(resolvido ? 'Reaberto.' : 'Resolvido. Se voltar a acontecer, reabre sozinho.'); recarregar(); } }),
      h('button.btn.perigo', { type: 'button', texto: 'Apagar', onclick: () => confirmar('Apagar erro', `Apaga as ${e.ocorrencias.length} ocorrências deste erro, com os prints.`, 'Apagar', async () => { await api('POST', `/erros/grupo/${e.fingerprint}/apagar`); location.hash = 'erros'; }) })),
    h('div.grade', {},
      h('section.caixa', {}, h('h2', { texto: 'Esta ocorrência' }), h('dl.dados', {},
        h('dt', { texto: 'Quando' }), h('dd', { texto: dataHora(e.happened_at || e.received_at) }),
        h('dt', { texto: 'Tela' }), h('dd', { texto: e.screen || '—' }),
        h('dt', { texto: 'Versão do app' }), h('dd', { texto: e.app_version || '—' }),
        h('dt', { texto: 'Android' }), h('dd', { texto: e.android || '—' }),
        h('dt', { texto: 'Aparelho' }), h('dd', { texto: e.device || '—' }),
        h('dt', { texto: 'Conta' }), h('dd', {}, e.user_id ? h('a', { href: `#contas/${e.user_id}`, texto: e.email || e.user_id }) : 'sem conta'),
        h('dt', { texto: 'Situação' }), h('dd', { texto: resolvido ? `resolvido por ${e.resolved_by} em ${dataHora(e.resolved_at)}` : 'aberto' }),
        e.context ? [h('dt', { texto: 'Contexto' }), h('dd', { texto: JSON.stringify(e.context) })] : null)),
      h('section.caixa', {}, h('h2', { texto: 'Print da tela' }), print)),
    h('section.caixa', {}, h('h2', { texto: 'Pilha' }), h('pre.pilha', { texto: e.stack || '(sem pilha)' })),
    h('section.caixa', {}, h('h2', { texto: `Ocorrências (${e.ocorrencias.length})` }),
      h('table', {}, h('tbody', {}, e.ocorrencias.map((o) => h(`tr.clicavel`, { onclick: () => { location.hash = `erros/${o.id}`; } },
        h('td', { texto: dataHora(o.received_at) }), h('td', { texto: o.screen || '—' }), h('td', { texto: o.app_version || '—' }), h('td', {}, o.device || '—', o.tem_print ? h('small', { texto: 'com print' }) : null)))))));
}

// ---------- moderação ----------
let verOcultas = false;
async function telaModeracao() {
  const { denuncias } = await api('GET', `/denuncias?ocultas=${verOcultas ? '1' : '0'}`);
  const lista = denuncias.length
    ? denuncias.map((d) => h('section.caixa', {},
      h('div.cabeca', {}, h('div', {}, h('b', { texto: `${d.posto}${d.cidade ? ` · ${d.cidade}` : ''}` }), h('p.pequeno', { texto: `Nota ${d.rating} · por ${d.autor || 'sem nome'} (${d.autor_email || 'sem conta'}) · ${data(d.created_at)}` })),
        h('div.acoes', {}, h('span.etiqueta.ruim', { texto: `${d.denuncias} ${d.denuncias === 1 ? 'denúncia' : 'denúncias'}` }), d.hidden ? h('span.etiqueta', { texto: 'oculta' }) : null)),
      d.comment ? h('p.comentario', { texto: d.comment }) : h('p.vazio', { texto: 'Sem comentário (só nota e itens).' }),
      d.tags?.length ? h('p.pequeno', { texto: d.tags.join(' · ') }) : null,
      h('div.acoes', {},
        d.hidden
          ? h('button.btn', { type: 'button', texto: 'Mostrar de novo', onclick: async () => { await api('POST', `/avaliacoes/${d.id}`, { ocultar: false }); telaModeracao(); } })
          : [h('button.btn.perigo', { type: 'button', texto: 'Ocultar', onclick: async () => { await api('POST', `/avaliacoes/${d.id}`, { ocultar: true }); aviso('Avaliação oculta.'); telaModeracao(); } }),
            h('button.btn', { type: 'button', texto: 'Manter (apagar denúncias)', onclick: async () => { await api('POST', `/avaliacoes/${d.id}`, { ocultar: false }); aviso('Mantida.'); telaModeracao(); } })],
        h('a', { href: `#contas/${d.autor_id}`, texto: 'Ver quem escreveu' }))))
    : [h('p.vazio', { texto: 'Nenhuma avaliação denunciada.' })];
  alvo.replaceChildren(
    cabecalho('Moderação', 'Avaliações de posto que alguém denunciou. Com 3 denúncias de pessoas diferentes, o comentário já some sozinho.',
      h('button.pilula', { type: 'button', role: 'switch', 'aria-checked': String(verOcultas), texto: 'Ver ocultas também', onclick: () => { verOcultas = !verOcultas; telaModeracao(); } })),
    ...lista);
}

// ---------- administradores ----------
async function telaAdmins() {
  const { admins } = await api('GET', '/admins');
  const mostrarSenha = (email, senha) => abrirModal('Senha provisória', h('div.caixa', {},
    h('p', { texto: `Passe para ${email} por um canal seguro. Ela aparece só agora.` }),
    h('p.segredo', { texto: senha }),
    h('p.pequeno', { texto: 'No primeiro acesso o painel pede uma senha nova e liga o código do aplicativo de autenticação.' })));
  const novo = () => {
    const email = h('input', { type: 'email' });
    const nome = h('input', { type: 'text' });
    const erro = h('p.erro-txt');
    const fechar = abrirModal('Novo administrador', h('div.caixa', {}, h('label.campo', {}, 'E-mail', email), h('label.campo', {}, 'Nome', nome), erro,
      h('button.btn.primario', { type: 'button', texto: 'Criar', onclick: async () => {
        try { const r = await api('POST', '/admins', { email: email.value, nome: nome.value }); fechar(); mostrarSenha(email.value, r.senha); telaAdmins(); } catch (e) { erro.textContent = e.message; }
      } })));
  };
  alvo.replaceChildren(
    cabecalho('Administradores', 'Quem entra neste painel.', h('button.btn.primario', { type: 'button', texto: 'Novo administrador', onclick: novo })),
    h('div.tabela-rolagem', {}, h('table', {},
      h('thead', {}, h('tr', {}, ['Nome', 'Situação', 'Último login', 'Ações'].map((t) => h('th', { texto: t })))),
      h('tbody', {}, admins.map((a) => h('tr', {},
        h('td', {}, a.name, h('small', { texto: a.email })),
        h('td', {}, a.active ? h('span.etiqueta.bom', { texto: 'ativo' }) : h('span.etiqueta', { texto: 'desativado' }), ' ', a.tem_2fa ? h('span.etiqueta', { texto: '2FA' }) : h('span.etiqueta.ruim', { texto: 'sem 2FA' }), a.must_change_password ? h('small', { texto: 'ainda com senha provisória' }) : null),
        h('td', { texto: dataHora(a.last_login_at) }),
        h('td', {}, h('div.acoes', {},
          h('button.link-btn', { type: 'button', texto: 'Senha provisória', onclick: () => confirmar('Senha provisória', `Gera uma senha nova para ${a.email} e derruba as sessões.`, 'Gerar', async () => { const r = await api('POST', '/admins', { email: a.email, nome: a.name }); mostrarSenha(a.email, r.senha); telaAdmins(); }) }),
          a.tem_2fa ? h('button.link-btn', { type: 'button', texto: 'Zerar 2FA', onclick: () => confirmar('Zerar 2FA', `${a.name} vai configurar o código de novo no próximo login.`, 'Zerar', async () => { await api('POST', `/admins/${a.id}`, { zerar2fa: true }); telaAdmins(); }) }) : null,
          a.id !== eu.id ? h('button.link-btn', { type: 'button', texto: a.active ? 'Desativar' : 'Ativar', onclick: async () => { try { await api('POST', `/admins/${a.id}`, { ativo: !a.active }); telaAdmins(); } catch (e) { aviso(e.message, 'erro'); } } }) : null))))))));
}

// ---------- registro ----------
async function telaRegistro() {
  const { registro } = await api('GET', '/registro');
  alvo.replaceChildren(
    cabecalho('Registro', 'Tudo o que foi feito no painel, inclusive logins que falharam. Últimas 300 ações.'),
    registro.length ? h('div.tabela-rolagem', {}, h('table', {},
      h('thead', {}, h('tr', {}, ['Quando', 'Quem', 'Ação', 'Conta', 'IP'].map((t) => h('th', { texto: t })))),
      h('tbody', {}, registro.map((r) => h('tr', {},
        h('td', { texto: dataHora(r.created_at) }),
        h('td', { texto: r.admin_name || '—' }),
        h('td', {}, r.action.replaceAll('_', ' '), r.details ? h('small', { texto: r.details }) : null),
        h('td', {}, r.user_id ? h('a', { href: `#contas/${r.user_id}`, texto: r.email || 'conta' }) : '—'),
        h('td', { texto: r.ip || '—' }))))))
      : h('p.vazio', { texto: 'Nada registrado ainda.' }));
}

iniciar().catch(() => telaLogin());
