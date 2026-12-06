---
name: Corrida Certa
colors:
  fundo: "#eeede8"
  superficie: "#faf9f6"
  rebaixo: "#e4e2dc"
  tinta: "#16171a"
  tinta-2: "#45474b"
  tinta-3: "#5c5e62"
  linha: "rgba(22,23,26,0.10)"
  linha-forte: "rgba(22,23,26,0.22)"
  acao: "#e5ae14"
  acao-texto: "#16171a"
  acao-tinta: "#7a5900"
  ok: "#246e41"
  alerta: "#9e4716"
  erro: "#b42a22"
  info: "#2a5ca8"
  dark-fundo: "#101113"
  dark-superficie: "#18191c"
  dark-tinta: "#f0efe9"
  dark-acao: "#f0c02e"
---

# Design System: Corrida Certa

Partes 1 a 5 descrevem os tokens (fonte: [`design/tokens.css`](design/tokens.css)).
A Parte 6 traz as regras que valem daqui pra frente: onde uma tela diverge, a regra
manda. A Parte 7 é a rotina de verificação obrigatória. Método: skill
[cara-propria](https://github.com/matheusmongarde/cara-propria).

## 0. Ficha

- **O que é:** copiloto financeiro de bolso para quem roda por aplicativo.
- **Para quem:** motorista de carro e entregador de moto, celular no suporte ou na mão, com pressa, sol na tela de dia e escuro à noite. Desconfia de app que coleta dados e de número sem fonte.
- **O que ganha em 5 segundos:** "esta corrida dá R$ X de lucro de verdade" e "o posto mais barato perto está a Y m".
- **A ação que conta:** decidir: aceitar ou recusar a corrida, e escolher onde abastecer.
- **A prova que existe:** preço da ANP, do Google e confirmado por motoristas, sempre com fonte e idade; os números do próprio motorista. Sem dado, a tela diz que não tem.

## 1. Atmosfera

**Asfalto e tinta de sinalização viária.** O app é feito do mesmo material da rua
onde o motorista passa o dia: chão de asfalto (escuro) ou cimento (claro), tinta
branca de faixa como texto, amarelo de faixa como única cor de clique, azul de
placa indicativa para informação e foco. Números com a voz da placa e do visor da
bomba de combustível: estreitos, pesados, tabulares.

- **Luz:** plana. Borda de 1px separa; sombra só no que flutua (folha de baixo, overlay).
- **Ação:** amarelo de faixa, tom sujo. No tema claro leva borda de asfalto, como placa de advertência.
- **Voz:** Archivo estreita (largura 72, peso 700–800) em título e número; Public Sans no texto.

Travas:
- sem vidro, gradiente, glow ou neon;
- sem emoji;
- nada das cores ou da composição de Uber, 99, iFood ou outro app de corrida;
- o amarelo nunca decora: é só clique e o bloco que mais importa.

Temas: **claro** (sol do meio-dia) e **escuro** (noite). O app segue o sistema e a
pessoa pode fixar. No canvas, cada tela tem o ajuste "tema".

## 2. Cores e papéis

Sempre o token, nunca o hex solto.

| Token | Claro | Escuro | Papel |
|---|---|---|---|
| `--fundo` | `#eeede8` cimento | `#101113` asfalto | atrás de tudo |
| `--superficie` | `#faf9f6` | `#18191c` | caixa, totem, folha |
| `--rebaixo` | `#e4e2dc` | `#212327` | campo, tecla, trilho, chip |
| `--tinta` / `-2` / `-3` | `#16171a` / `#45474b` / `#5c5e62` | `#f0efe9` / `#b8b9b5` / `#8e908d` | texto |
| `--linha` / `-forte` | asfalto 10% / 22% | branco 8% / 18% | bordas |
| `--acao` | `#e5ae14` + borda `#16171a` | `#f0c02e` | botão primário, item ativo, um bloco cheio |
| `--acao-tinta` | `#7a5900` | `#f0c02e` | sobrelinha, ponto final, texto na cor de ação |
| `--ok` / `--alerta` / `--erro` | `#246e41` / `#9e4716` / `#b42a22` | `#6ccb93` / `#ee9155` / `#f08378` | só estado |
| `--info` / `--foco` | `#2a5ca8` | `#8ab0ee` | link, informação, anel de foco |

**Semáforo da corrida** (igual nos dois temas; cada estado tem forma própria):

| Estado | Fundo | Texto | Forma |
|---|---|---|---|
| Compensa | `#1e7a47` | branco (5,3:1) | círculo |
| Avaliar | `#f0a43a` | asfalto (8,6:1) | quadrado |
| Não compensa | `#8f231c` | branco (8,7:1) | triângulo |

**Contraste conferido por script.** Todo texto passa 4,5:1 na superfície, no
fundo e no rebaixo, nos dois temas. O amarelo contra o cimento dá 1,7:1, e por
isso a borda de asfalto é obrigatória no claro.

**Fontes de preço** (entidade com cor e símbolo fixos em todo lugar):

| Fonte | Cor | Símbolo |
|---|---|---|
| Motoristas (confirmado) | `--ok` | visto |
| Aguardando confirmação | `--alerta` | relógio |
| Google | `--tinta-2` | globo |
| ANP | `--tinta-2` | prédio |

## 3. Tipografia

- **Archivo** (`.display`, `.num`): largura 72, peso 800 no título e 700 no número, tracking −0,03em / −0,02em, `tabular-nums` sempre.
- **Public Sans** (`.tela`): texto, corpo 16px / 1,5.

Escala 1,25 a partir de 16: **13 · 16 · 20 · 25 · 31 · 39 · 49 · 61 · 76**.

- Rótulo: 13px, maiúsculas, tracking +0,06em.
- Leitura: nunca abaixo de 16px. 13px só para rótulo e metadado.
- Preço na lista: 31. Preço no totem: 39. Número gigante: 76.

No app as duas fontes vão empacotadas (`res/font`), sem download.

## 4. Componentes

- **Botão de ação:** altura 48–56px, raio 10, fundo `--acao`, texto `--acao-texto` peso 700, borda 1,5px `--acao-borda`. Um por tela. Texto diz o que acontece ("Enviar preço", "Ir até o posto").
- **Botão de linha:** superfície, borda `--linha-forte`, texto tinta. **Fantasma:** só texto tinta 2.
- **Tecla (teclado de preço):** 64px de altura, raio 10, fundo rebaixo, número em Archivo 31.
- **Chip de filtro:** 44px de alvo, raio pílula; ativo = tinta cheia com texto fundo (não amarelo: o amarelo é do bloco que importa).
- **Caixa:** superfície, borda 1px `--linha`, raio 16, sem sombra. Nunca caixa dentro de caixa.
- **Totem de preços:** uma caixa só, linhas separadas por `--linha`, preço à direita em Archivo 39.
- **Folha de baixo:** raio 24 no topo, `--sombra-alta`, alça 40×4.
- **Selo de fonte:** ícone 16 + texto 13 na cor da entidade. Sem pílula colorida.
- **Estado vazio:** diz o que vai aparecer e como fazer aparecer ("Sem preço recente · seja o primeiro a informar"), com uma ação.
- **Ícones:** Lucide, traço 2, tamanhos 16/20/24. Exceção única: os três ícones do sinal (Compensa, Avaliar, Não compensa), desenhados para o projeto (`sinal_*.xml` no app, `icones/*.svg` no canvas). Cada um tem forma própria e vem sempre com a palavra ao lado.
- **Marcadores A e B no mapa:** A em `--tinta`, B em `--info` (azul), letra em `--fundo`. Nunca amarelo: o pino não é clique.
- **Pinos de posto no mapa:** sem agrupar, cada posto no seu lugar. Pílula com a bomba e o preço, haste e ponto na ponta; o mais barato em `--tinta` cheia e sempre por cima; sem preço, só a bomba num círculo de 24. Quando um pino taparia outro, o de menor prioridade vira bolinha no lugar exato (com preço: aro em `--tinta`; sem preço: ponto `--tinta-2`). Prioridade: mais barato, depois os com preço do menor ao maior, depois os sem preço. Aproximar o mapa devolve os pinos. Sombra curta só nos pinos (flutuam sobre o mapa).
- **Chave (liga/desliga):** ligada em `--tinta` com bolinha `--fundo`, desligada em `--rebaixo`. Não é amarela: o amarelo da tela é do botão que salva.

## 5. Layout

- Celular primeiro: 360 e 390 de largura. Margem lateral 16px.
- Espaço base 8: 8 · 16 · 24 · 32 · 40 · 48 · 64. 4px só dentro de componente pequeno.
- Ritmo: 16 dentro do bloco, 24 entre blocos do mesmo assunto, 40–48 na troca de assunto.
- Raios: controle 10, caixa 16, folha 24, pílula 999.
- Movimento: 120ms (toque), 180ms (entrada), 260ms (folha), sempre desligado com movimento reduzido.
- **No Android (Compose):** os mesmos nomes viram `CorridaCores`, `CorridaTipos` e `CorridaEspacos` em `ui/tema`, com claro e escuro. Mudou aqui, muda lá.

## 6. Regras daqui pra frente

### 6.1 Moldura igual em toda tela
Sobrelinha (traço de faixa amarelo + texto em maiúsculas na `--acao-tinta`), título
em Archivo com **ponto final na cor de ação**, uma linha de subtítulo, controles à
direita (no celular descem).

### 6.2 Miolo diferente em cada tela
Cada tela tem UMA estrutura dominante, nomeada antes de montar (6.8). Telas
vizinhas no fluxo nunca repetem a forma.

### 6.3 Números
Número em Archivo `tabular-nums` + rótulo pequeno em maiúsculas. Preço sempre com 3
casas, como na bomba (6,099). Toda informação de preço mostra **fonte e idade**.

### 6.3.1 Estrelas
Estrelas da avaliação em `--tinta` (cheia) e `--tinta-3` (vazia), traço Lucide. Nunca amarelas: o amarelo é só clique.

### 6.4 Caixas e cor de ação
Borda 1px, sem sombra. **Um único bloco cheio de amarelo por tela** (traços de progresso, barras, chaves e caixas marcadas vão em `--tinta`): o número ou a
ação que mais importa. Quando um formulário se abre dentro da tela (ex.: editar a meta
em Ganhos), o botão dele fica com o amarelo e os outros botões da tela viram botão de linha.

### 6.5 Imagem e ícone
Sem foto de banco. Mapa é o único "visual" grande. Ícones só Lucide, menos os três do sinal (ver 4). Emoji nunca.

### 6.6 Pouco texto
Nenhum parágrafo onde caiba um número ou um botão. Subtítulo: uma linha.

### 6.7 Acessibilidade e uso no carro
- AA nos dois temas (conferido).
- Leitura ≥ 16px.
- Toque ≥ 44px; ação principal ≥ 48px e ao alcance do polegar (metade de baixo da tela).
- Funciona a 360px sem rolagem horizontal.
- Semáforo com cor + forma + palavra.
- Movimento reduzido respeitado.

### 6.8 Estrutura dominante de cada tela

| Tela | Estrutura dominante | Por quê |
|---|---|---|
| Combustível · início | **Mapa** + folha com o mais barato | posto é coisa que tem lugar; a pergunta é "onde?" |
| Detalhe do posto | **Totem de preços** | espelha a placa real do posto que o motorista já sabe ler |
| Informar preço | **Número gigante** (visor da bomba) + teclado | a tela existe para digitar um número |
| Confere? | **Pôster de decisão** | uma decisão por vez, com um toque |
| Perfil | **Rota de níveis** (estrada vertical com marcos de km 0, 50, 200 e "você está aqui"), abaixo da identidade: foto redonda (iniciais quando não há foto) + nome como título | progresso visível até "Confiável", na linguagem da estrada |
| Detalhe do posto · avaliação | seção abaixo do totem: **nota grande + itens com contagem + comentários** com foto e nome | o motorista decide pelo que importa na rua (calibrador, Pix, banheiro, segurança à noite) |
| Quem informou o preço | linha discreta abaixo da fonte no totem: avatar de 20 dp + "por Nome · Nível" (tinta 2, nunca amarelo); no "Confere?" o avatar sobe para 40 dp ao lado de "Informado há X por Nome" | dá rosto ao preço sem competir com o número |
| Avaliar posto | **Ficha de vistoria** (nota de 1 a 5 + itens marcáveis + comentário curto) | é a checagem que o motorista já faz de cabeça ao parar |
| Custo do veículo · cadastro | **Etapas** (uma pergunta por tela, título com "?", traços de progresso em `--tinta` como no "Confere?", prévia "Até aqui R$ X por km", "Continuar" amarelo e "Pular esta etapa") | o cadastro longo vira 5 perguntas curtas, como a ficha de avaliação do posto |
| Custo do veículo · resumo | **Prontuário** (título = custo por km; cartão "A conta"; uma linha por parte com "Corrigir", que abre só aquela etapa) | lido de relance e corrigido no lugar |
| Botão "i" | círculo com borda forte no canto da moldura; abre um quadro "Como funciona" com tópicos curtos e "Entendi" | explicação sob demanda, sem poluir a tela |
| Compensa desviar? | **Veredito + conta** dentro do detalhe do posto: ✓ verde "Compensa." ou ✕ vermelho "Não compensa." (cor + forma + palavra) e as linhas economia, desvio, sobra | a decisão vem com a prova |
| Entrada | **Boas-vindas** (nome do app em display, 3 promessas numeradas, "Criar conta" amarelo e "Entrar" em linha) e formulários de conta com uma ação só | primeira impressão curta, sem cadastro longo antes da hora |
| Corridas | **Extrato** (sobrou no bolso em display, períodos em pílulas, faixa por km / por hora / corridas, corridas por dia com sinal em cor + forma e selo de origem, botão fixo "Registrar corrida") | é dinheiro e histórico |
| Registrar corrida | **Número grande** (valor da corrida) + três campos curtos e o resultado com sinal e conta enquanto digita | uma pergunta numérica, a resposta aparece na hora |
| Ganhos | **Meta do período** (dia, semana ou mês, igual à pílula escolhida: "faltam R$ 85." + barra) + turno + números + por plataforma + PDF/CSV | responde quanto falta |
| Editar meta | **Número gigante** (meta por dia) + 7 botões de dias numa linha só + semana e mês calculados; chave "Valor diferente de meta diária/semanal/mensal" abre dois campos | a pessoa pensa no dia; a semana e o mês saem da conta |
| Corrida particular | **Trajeto A→B** (dois campos de lugar, km e minutos pela rua, valor digitado) | corrida sem app: o km sai do mapa, o valor do motorista |
| Ajustar no mapa | **Mapa com pino fixo no centro** (o mapa anda, o pino fica), endereço embaixo e "Confirmar local" | igual aos apps de corrida que o motorista já usa |
| Esqueci a senha | formulário de **uma ação por passo** (e-mail → código de 6 dígitos + senha nova) | recuperar sem suporte |
| Aviso da oferta | **Notificação do Android** com o ícone do sinal, "Essa corrida compensa / deve ser avaliada / não compensa" e a conta numa linha; nada desenhado por cima do app da plataforma | o motorista decide no app dele; o nosso só avisa e, se ele aceitar, registra |
| Sinal pela tela | **Painel de controle** (permissões, exemplo dos três avisos, captura para calibrar) | "está tudo ligado?" |

### 6.9 Telas no canvas
O design vivo está no canvas "Corrida Certa — design do app", hoje com 24 telas
(entrada, cadastro do veículo, combustível, corridas, ganhos, meta, perfil e permissões),
cada uma no escuro e no claro. Na primeira verificação (05/12/2026), as 6 telas passaram
nas 24 medições (2 temas × 360 e 390 px), sem falha de contraste, toque, texto,
rolagem horizontal ou emoji, e com 2 famílias de fonte.

Na revisão de 06/12/2026 (24 telas, regras de 4 e 6): o B amarelo dos mapas virou azul,
as legendas de 11–12px subiram para 13px, as pílulas de 36px do aviso subiram para 44px,
a chave da meta deixou de ser amarela e os textos de "Sinal pela tela" passaram a dizer
que o app só avisa e registra a corrida aceita. Fica um meio-termo aceito: os 7 botões de
dias da meta têm ~39px de largura a 360px (altura 44), para caberem numa linha.

## 7. Rotina de verificação visual

Obrigatória em toda tarefa que mexe em tela.

1. Varredura estática da skill (`scripts/varredura.mjs`) sem ERRO.
2. Abrir a tela em 360 e 390px, claro e escuro. Esta é uma interface de celular: 1440px só vale para uma futura versão web.
3. Rodar `scripts/medir-no-navegador.js` da skill no console.
4. Passar a lista anti-IA da skill olhando o print.
5. Corrigir e repetir até não sobrar falha. Prints não vão para o repositório.
