<div align="center">

<img src="docs/logo.svg" width="112" alt="Logo do Corrida Certa: três traços de faixa amarela subindo na pista" />

# Corrida Certa

**Quanto sobra de verdade em cada corrida. Para motorista de aplicativo e entregador.**

Avisa se a oferta compensa antes de você aceitar, registra a corrida sozinho, calcula o custo real do seu veículo por km e mostra o posto mais barato perto, com preços da ANP conferidos pelos próprios motoristas.

[![Licença MIT](https://img.shields.io/badge/licen%C3%A7a-MIT-22c55e?style=flat-square)](#-licença)
[![Android 8+](https://img.shields.io/badge/Android-8%2B-3ddc84?style=flat-square&logo=android&logoColor=white)](#app-android)
[![Kotlin + Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff?style=flat-square&logo=kotlin&logoColor=white)](#tecnologias)
[![Node 22+](https://img.shields.io/badge/node-22%2B-3b82f6?style=flat-square&logo=node.js&logoColor=white)](#servidor)
[![Preços da ANP](https://img.shields.io/badge/pre%C3%A7os-ANP%20%2B%20comunidade-f0c02e?style=flat-square)](#de-onde-vêm-os-preços)

<br />

<a href="#instalação-rápida"><img src="https://img.shields.io/badge/%E2%AC%87%20Como%20instalar-101113?style=for-the-badge" alt="Como instalar" height="44" /></a>
&nbsp;
<a href="https://x.com/Rakiidan"><img src="https://img.shields.io/badge/@Rakiidan-siga%20no%20X-000000?style=for-the-badge&logo=x&logoColor=white" alt="Siga @Rakiidan no X" height="44" /></a>

<a href="#-pedágio"><img src="https://img.shields.io/badge/Pix-doe%20qualquer%20valor-32BCAD?style=for-the-badge&logo=pix&logoColor=white" alt="Doe por Pix" height="44" /></a>
&nbsp;
<a href="https://buymeacoffee.com/mastof"><img src="https://img.shields.io/badge/Buy%20me%20a%20coffee-apoie%20o%20projeto-FFDD00?style=for-the-badge&logo=buymeacoffee&logoColor=black" alt="Apoie o projeto no Buy Me a Coffee" height="44" /></a>

<br /><br />

<table>
  <tr>
    <td><img src="docs/telas/combustivel.png" width="200" alt="Combustível: o posto mais barato perto, no mapa" /></td>
    <td><img src="docs/telas/corridas.png" width="200" alt="Corridas: quanto sobrou no bolso na semana, corrida a corrida" /></td>
    <td><img src="docs/telas/veiculo.png" width="200" alt="Veículo: custo por km com a conta linha por linha" /></td>
    <td><img src="docs/telas/ganhos.png" width="200" alt="Ganhos: lucro líquido e quanto falta para a meta" /></td>
  </tr>
</table>

</div>

## 🪙 Pedágio

O Corrida Certa tem tudo o que importa de graça, e o código está inteiro aqui. Se ele te ajudou a rodar melhor e você quiser apoiar o desenvolvimento, deixe um pedágio de qualquer valor:

- **Pix (chave aleatória):**

  ```
  bfcafb30-b1ea-4cfd-bb37-780df49acad8
  ```

- **Buy Me a Coffee:** https://buymeacoffee.com/mastof
- ⭐ Uma estrela aqui no repositório também ajuda muito.

**Novidades, dúvidas e sugestões:** me siga no X, [@Rakiidan](https://x.com/Rakiidan).

## Instalação rápida

Precisa do **Node.js 22 ou mais novo** e do **pnpm**. O servidor sobe com um Postgres embutido, sem Docker:

```powershell
git clone https://github.com/mastof/corrida-certa.git
cd corrida-certa/backend
pnpm install
copy .env.example .env      # preencha APP_SECRET (veja o comentário no arquivo)
pnpm dev                     # API em http://localhost:3000
```

No Mac ou Linux, troque `copy` por `cp`. Para o app, abra a pasta `android/` no Android Studio ou rode `.\gradlew.bat assembleDebug` (veja [App Android](#app-android)). O app de debug no emulador já fala com o servidor local em `http://10.0.2.2:3000`.

> Sem paciência? Com `DATABASE_URL=pglite:./.data/pglite` no `.env`, o banco é um arquivo na pasta e não precisa instalar nada.

## Atualizações

- **06/12/2026 · Freemium.** O que importa continua grátis: combustível, custo do veículo, extrato à mão, ganhos e meta do dia. O **Pro** (assinatura pela Google Play, com 7 dias grátis) libera a automação: sinal da oferta, corridas pelos avisos, importar extrato, PDF e planilha do mês, metas separadas e turnos. Quando o Pro acaba, nenhum dado é apagado.
- **06/12/2026 · Painel de administração e relatório de erros.** Painel num caminho secreto, com login próprio e verificação em duas etapas. Quando o app quebra, ele manda sozinho o erro com um print **da própria tela** (nunca de outro app).
- **06/12/2026 · Importar extrato.** Pacote de dados da plataforma (ZIP ou CSV) ou print da tela de ganhos, lido no próprio celular. Prévia antes de importar, sem repetir corrida.
- **06/12/2026 · Sinal da oferta (beta).** O app lê a oferta na tela da Uber, 99, iFood ou inDrive e avisa "Essa corrida compensa", "deve ser avaliada" ou "não compensa". Se você aceitar lá, a corrida entra sozinha no extrato. O app nunca toca na tela nem aceita corrida por você.
- **05/12/2026 · Primeira versão. 🚗** Postos e preços (ANP, OpenStreetMap e comunidade), custo real por km, extrato de corridas, ganhos com meta, corrida particular de A até B e recuperação de senha.

## Sobre

Quem roda por aplicativo vê o valor da corrida, mas não vê o que ela custa. O Corrida Certa junta o que falta para fazer a conta: o custo do **seu** veículo por km (combustível, manutenção, seguro, parcela), o preço do combustível perto de você e o registro de cada corrida. Com isso ele responde, na hora, quanto sobra no bolso.

> Os dados financeiros são seus. Custo do veículo, turnos e abastecimentos ficam no celular. O extrato fica na sua conta para voltar quando você trocar de aparelho, e o painel de administração nunca mostra valores de corrida, custo nem localização.

## O que o app reúne

- **Sinal da oferta:** chegou uma oferta, o aviso diz se compensa, com R$ por km, quanto sobra e R$ por hora, pelo custo do seu veículo. Silencioso (a plataforma já apita) e some em 1 minuto.
- **Extrato de corridas:** sobrou no bolso no dia, na semana e no mês, com o sinal de cada corrida em cor, forma e palavra (dá para ler sem distinguir cores).
- **Quatro jeitos de registrar:** à mão, pela tela, pelos avisos das plataformas ou importando o extrato. Corrida particular (sem aplicativo) calcula o km de A até B pela rua.
- **Custo do veículo:** carro ou moto, uma ou mais energias (gasolina, etanol, diesel, GNV e elétrico, cada uma na sua unidade), manutenção e custos do mês viram um número só: **R$ por km**. Lembra de óleo, pneus e revisão pela quilometragem.
- **Combustível:** mapa com o posto mais barato num raio de 3 km, preço de cada combustível com fonte e idade, e o cálculo **"compensa desviar?"** (economia no tanque menos o custo da ida e volta pela rua).
- **Comunidade:** motoristas informam e conferem preços estando no posto, avaliam (Pix, calibrador, banheiro, segurança à noite) e sobem de nível.
- **Ganhos e meta:** lucro líquido, meta do dia (a semana e o mês saem da conta), turnos com lucro por hora online, ganhos por plataforma e o mês em PDF ou planilha para o contador.
- **Valor como na maquininha:** nos campos de R$, os números entram pela direita (1 → 0,01; 125 → 1,25).

## Telas

<table>
  <tr>
    <td width="33%" valign="top"><img src="docs/telas/combustivel.png" width="240" alt="Combustível" /><br /><b>Combustível:</b> o posto mais barato perto e a lista por preço.</td>
    <td width="33%" valign="top"><img src="docs/telas/posto.png" width="240" alt="Detalhe do posto" /><br /><b>Posto:</b> cada combustível como no totem, com fonte e idade, e o "compensa desviar?".</td>
    <td width="33%" valign="top"><img src="docs/telas/veiculo.png" width="240" alt="Custo do veículo" /><br /><b>Seu custo por km:</b> a conta linha por linha, cada parte com "Corrigir".</td>
  </tr>
  <tr>
    <td valign="top"><img src="docs/telas/corridas.png" width="240" alt="Corridas" /><br /><b>Corridas:</b> sobrou no bolso, por km, por hora e cada corrida com o seu sinal.</td>
    <td valign="top"><img src="docs/telas/ganhos.png" width="240" alt="Ganhos" /><br /><b>Ganhos:</b> lucro líquido, quanto falta para a meta e o turno.</td>
    <td valign="top"></td>
  </tr>
</table>

## Grátis e Pro

| Grátis, para sempre | Pro (assinatura) |
| --- | --- |
| Combustível inteiro: mapa, preços, "Confere?", avaliações e níveis | Sinal da oferta pela tela, com a corrida aceita entrando sozinha no extrato |
| Custo do veículo e lembretes de manutenção | Corridas pelos avisos das plataformas |
| Extrato à mão e corrida particular | Importar extrato (ZIP, CSV ou print) |
| Ganhos do período e meta do dia | PDF e planilha do mês |
| Histórico dos últimos 3 meses | Histórico completo, metas separadas e turnos |

Assinatura pela Google Play (`corrida_certa_pro`): **R$ 9,90 por mês** ou **R$ 79,90 por ano**, com 7 dias grátis na primeira vez. Sem anúncios em nenhum plano. Quando o Pro acaba, nada é apagado: os leitores param, as corridas antigas ficam guardadas e voltam se você assinar de novo.

## De onde vêm os preços

```
          toda semana                                  o tempo todo
┌─────────────────────────────┐            ┌──────────────────────────────────┐
│ ANP – cadastro (~46 mil)    │──┐         │ Motorista informa preço / posto  │
│ ANP – preços (4 semanas)    │──┤   base  │ Outros confirmam ou negam        │
│ OpenStreetMap – localização │──┼──► de   │ Reputação define o peso do voto  │
│ Google Places (opcional)    │──┘ postos  │                                  │
└─────────────────────────────┘            └──────────────────────────────────┘
                                     │
                     GET /v1/stations/nearby → preço mais recente + fonte + idade
```

| Fonte | Frequência | Vale por | Observação |
| --- | --- | --- | --- |
| Comunidade (confirmado) | tempo real | 7 dias | precisa de validação (abaixo) |
| Google Places `fuelOptions` | semanal | 14 dias | opcional, só nas regiões cadastradas (tem custo) |
| ANP · levantamento de preços | semanal | 30 dias | amostra: nem todo posto é pesquisado |

O preço exibido é a observação **válida mais recente**. Em empate, vale a comunidade, depois o Google, depois a ANP. A API sempre devolve a fonte e a data, para o app mostrar "R$ 6,09 · informado por motoristas há 2 h".

### Validação colaborativa

As regras ficam em [`backend/src/domain/rules.ts`](backend/src/domain/rules.ts):

- **Tem que estar no posto:** para informar ou votar, o GPS precisa estar a até **300 m**.
- **Placar:** a contribuição começa com o peso de quem informou, e cada voto soma ou tira o peso de quem votou. Confirma com **3 pontos** e é recusada com **−2**.
- **Peso por nível:** suspeito 0,5 · novato 1 · colaborador 1,5 · confiável 2. O preço de quem é confiável vale na hora.
- **Preço suspeito** (mais de 25% longe do preço atual do posto ou da mediana da cidade) precisa de **5 pontos** e nunca é confirmado sozinho. **Preço absurdo** (fora da faixa de cada combustível) é recusado na hora.
- **Mesmo preço** (±R$ 0,02) informado por outra pessoa conta como confirmação. Preço diferente não conta contra: o preço pode ter mudado de verdade.
- **Pontos:** preço confirmado +10, recusado −15, votou com a maioria +2, contra a maioria −2. Depois de 30 dias sem participar, −5 por semana parada, sem nunca passar de zero (ninguém vira suspeito por sumir).
- **Validade:** preço pendente expira em 48 h; mudança de posto, em 14 dias. Limite de 30 contribuições por pessoa a cada 24 h.

Tipos de contribuição: `price` (preço de um combustível), `station_location` (corrigir o pino), `station_closed` (posto fechou) e `new_station` (posto que não está na base).

### Localização dos postos

O cadastro da ANP **não tem coordenadas**. A fonte grátis é o **OpenStreetMap** (postos `amenity=fuel` pela Overpass), ligado à ANP pelo CNPJ quando a tag existe, ou por CEP + número + nome, ou por rua + número na mesma cidade. O importador também completa o zero que a ANP tira da frente do CEP ("04532-000" vira "4532000"). Quem continua sem par ganha lugar pelo endereço, com o `pnpm job:enderecos`.

Com o Google ligado, cada lugar é ligado ao posto da ANP pelo **CEP**, depois pelo **número** e pela **semelhança do nome**; na dúvida, o vínculo não é feito. A localização corrigida pela comunidade sempre vale mais que a do Google.

## Servidor

Pasta [`backend/`](backend/): Node.js, Fastify, Postgres (ou PGlite, o Postgres embutido) e zod.

**Banco:** escolha um dos dois.

- **Sem Docker:** `DATABASE_URL=pglite:./.data/pglite` no `.env`. Bom para desenvolvimento.
- **Com Docker:** `docker compose up -d` e a `DATABASE_URL` do exemplo. Em produção, use Postgres.

```powershell
pnpm migrate
pnpm area:add "Paulista" -23.5646 -46.6527 3000   # região que o OpenStreetMap (e o Google) vão cobrir
pnpm job:weekly                                    # ANP + OpenStreetMap (+ Google, se houver chave)
pnpm dev                                           # API em http://localhost:3000
pnpm test
```

**Agendamento:** rode `pnpm job:weekly` toda segunda às 05:00 (a ANP publica na sexta), por cron, GitHub Actions ou o agendador do seu provedor. Ele já aplica a perda de pontos por inatividade. O próprio servidor, sem agendar nada, expira as pendências e apaga os relatórios de erro com mais de 90 dias de hora em hora, e uma vez por dia confere de novo as assinaturas ativas na Play (pega reembolso e revogação).

> **PGlite é um processo só.** Com o servidor no ar, um job (`pnpm job:*`, `pnpm migrate`, `pnpm criar-admin`) abriria o mesmo banco junto e poderia corrompê-lo, então os jobs se recusam a rodar e explicam o motivo. **Pare o servidor** e use `FORCAR=1` (PowerShell: `$env:FORCAR=1; pnpm job:weekly`). O servidor aplica as migrações sozinho ao subir.

**Atrás de proxy (Caddy ou nginx):** `TRUST_PROXY` recebe o endereço do proxy (ex.: `127.0.0.1`; vários com vírgula, aceita rede como `10.0.0.0/8`) ou quantos proxies há na frente (`1`). `true` é recusado, porque deixaria qualquer um escolher o próprio IP e furar os limites de tentativa. Use também `HOST=127.0.0.1`, para o servidor só escutar o proxy.

**E-mail:** o projeto não escolhe provedor. Configure `MAIL_WEBHOOK_URL` (e, se precisar, `MAIL_WEBHOOK_TOKEN`) com qualquer serviço que receba `{ to, subject, text }` por POST. Em desenvolvimento, o código de recuperação aparece no log; em produção, sem e-mail configurado, o pedido responde 503.

**Custo do Google:** o campo `fuelOptions` é cobrado no SKU mais caro da Places API (Nearby Search Enterprise + Atmosphere). Por isso o job só consulta as regiões cadastradas, para em `GOOGLE_MAX_REQUESTS_PER_RUN` (padrão 200) e só divide uma área quando a busca volta cheia. Confira a tabela de preços da Google Maps Platform antes de aumentar o limite.

### API

O app cria a conta (`POST /v1/auth/register`) ou entra (`POST /v1/auth/login`) e recebe um `token`, que vai no cabeçalho `Authorization: Bearer <token>`. Senhas com scrypt e sal. Trocar a senha derruba os tokens dos outros celulares.

| Método | Rota | O que faz |
| --- | --- | --- |
| POST | `/v1/auth/register` | `{ email, password }` (8+ caracteres) → `{ user, email, token }`. Com um token anônimo antigo, liga e-mail e senha ao mesmo usuário. E-mail repetido → 409 `email_taken`; 5 tentativas por e-mail a cada 15 min e 20 por IP por hora |
| POST | `/v1/auth/login` | `{ email, password }` → `{ user, email, token }` |
| POST | `/v1/auth/forgot` | `{ email }` → 202, exista ou não a conta; manda um código de 6 dígitos (15 min, 5 tentativas) |
| POST | `/v1/auth/reset` | `{ email, code, password }` → `{ user, email, token }`; derruba os outros tokens |
| POST | `/v1/users` | usuário anônimo (legado). 10 por hora por IP e 300 por hora no total |
| GET / PATCH | `/v1/me` | perfil, nível, peso do voto, inatividade e Pro · `{ name }` (2 a 40 letras; `null` remove) |
| PUT / DELETE | `/v1/me/photo` | foto (`image/jpeg`, `png` ou `webp`, até 300 KB) |
| GET | `/v1/users/:id/photo` | serve a foto (cache de 1 dia) |
| GET / PUT | `/v1/me/vehicle` | configuração do veículo (JSON do app, até 32 KB) |
| GET | `/v1/rides?from&to` | corridas do período → `{ rides, limitedFrom, hidden }`. Sem Pro, vai no máximo até o 1º dia do mês retrasado; `hidden` diz quantas e quanto ficou de fora |
| PUT / DELETE | `/v1/rides/:id` | grava, corrige ou apaga a corrida (id uuid do app: reenviar não duplica) |
| GET | `/v1/stations/nearby?lat&lng&radius=3000&fuel=GASOLINA&sort=price` | postos perto, com preços e pendências |
| GET | `/v1/stations/:id` | detalhe, preço por fonte, pendências e resumo das avaliações |
| GET / POST | `/v1/stations/:id/reviews` | avaliações do posto · `{ rating, tags, comment, position }` |
| POST | `/v1/reviews/:id/reports` | denuncia um comentário (com 3 pessoas, ele some). Pede conta com e-mail |
| POST | `/v1/contributions` | informar preço ou corrigir o posto (tipos acima) |
| POST | `/v1/contributions/:id/votes` | `{ vote: 1 \| -1, position }`. Pede conta com e-mail |
| GET | `/v1/contributions/nearby?lat&lng` | pendências por perto, para o app perguntar "Confere?" |
| POST | `/v1/billing/play` | confere a compra na Google Play e libera o Pro |
| POST | `/v1/errors` | relatório de erro do app (com print opcional da tela do app) |

Exemplo de preço informado:

```json
POST /v1/contributions
{ "kind": "price", "stationId": 123, "fuel": "GASOLINA", "price": 6.09,
  "position": { "lat": -23.5646, "lng": -46.6527 } }
```

Combustíveis: `GASOLINA`, `GASOLINA_ADITIVADA`, `ETANOL`, `DIESEL`, `DIESEL_S10`, `GNV`.

**Avaliação de posto** ([`backend/src/domain/avaliacoes.ts`](backend/src/domain/avaliacoes.ts)): só avalia quem está no posto (até 300 m), uma avaliação por pessoa por posto (pode refazer depois de 30 dias), itens `pix`, `calibrador`, `banheiro`, `agua_cafe`, `seguro_noite` e `atendimento_rapido`, e comentário de até 280 letras. Preço da comunidade traz `author: { id, name, level, photoUrl }`; da ANP ou do Google, `author: null`.

## App Android

Pasta [`android/`](android/): Kotlin e Jetpack Compose, Android 8 ou mais novo (minSdk 26). Precisa do **JDK 21** e do **Android SDK 37** (pode ser o do Android Studio). Crie `android/local.properties` com `sdk.dir=<caminho do SDK>`.

```powershell
cd android
.\gradlew.bat assembleDebug testDebugUnitTest
```

O visual segue o [`DESIGN.md`](DESIGN.md): as cores do app espelham [`design/tokens.css`](design/tokens.css), e o teste `TokensTest` quebra se os dois se separarem. Mapa com MapLibre e os vetores grátis do OpenFreeMap, com o crédito do OpenStreetMap sempre visível.

### Como cada parte funciona

- **Sinal da oferta (beta):** `tela/LeitorTela.kt` é um serviço de acessibilidade que só recebe eventos dos pacotes da Uber, 99, iFood e inDrive ([`res/xml/leitor_tela.xml`](android/app/src/main/res/xml/leitor_tela.xml)). Lê o texto da oferta, avisa pelo canal "Sinal da oferta" e, se em seguida aparecer a tela de "indo buscar", salva a corrida no extrato. Nunca toca na tela nem desenha por cima do app da plataforma. Regras em `dados/LeitorOfertas.kt` (testes em `OfertasTest`). No app de debug, Perfil › Registro de corridas › Sinal pela tela › **Simular uma oferta** testa sem as plataformas.
- **Calibrar com ofertas reais:** o modo de captura guarda as telas das plataformas sem nomes nem endereços (`dados/Captura.kt`). O motorista roda um dia, exporta o .txt e manda, e cada linha traz o texto da tela e o que o leitor entendeu.
- **Corridas pelos avisos:** `notificacoes/LeitorNotificacoes.kt` só olha os apps que a pessoa escolheu. Regras em `dados/LeitorCorridas.kt` (testes em `LeitorTest`). Para testar no debug:

  ```powershell
  adb shell cmd notification post -S bigtext -t "Viagem concluída" teste1 "Você ganhou R$ 24,90 · 8,4 km · 22 min"
  ```

- **Importar extrato:** `dados/Importar.kt` acha as colunas pelo sentido em qualquer ZIP ou CSV, e `dados/LerPrint.kt` lê o print com o ML Kit, no próprio celular. Corrida com km vai para o extrato; sem km, para "a conferir". Testes em `ImportarTest`.
- **Custo do veículo:** contas em [`dados/Veiculo.kt`](android/app/src/main/java/app/corridacerta/dados/Veiculo.kt) e `dados/Energia.kt` (testes em `VeiculoTest` e `EnergiaTest`). Fica só no celular.
- **Compensa desviar? e corrida particular:** a distância pela rua vem do [OSRM](https://project-osrm.org/) e a busca de endereço do [Nominatim](https://nominatim.org/). Os servidores públicos são para uso leve; para lançar, use instâncias próprias (`RotasOsrm(base = ...)`, `NominatimGeocodificador(base = ...)`). Sem resposta, a conta usa linha reta e diz isso na tela.
- **Ganhos e PDF:** contas em `dados/Ganhos.kt` e `dados/RelatorioMes.kt`; o PDF é desenhado com o `PdfDocument` do Android, sem biblioteca extra.
- **Pro:** `dados/Pro.kt`, `assinatura/Assinatura.kt` (Play Billing 7) e `ui/telas/pro/`. O app guarda a última resposta do servidor e vale sem internet por até 7 dias. Para testar a compra: crie o produto no Play Console, publique numa faixa de teste interno e use uma conta de teste de licença.
- **Bateria:** nada roda o tempo todo. Os leitores são acordados pelo próprio Android só quando um app de plataforma muda a tela ou avisa; não há serviço em primeiro plano nem GPS em segundo plano. O lembrete de manutenção é um trabalho diário que espera bateria boa.

> **Play Store:** serviços de acessibilidade precisam de justificativa na ficha da loja. E atenção ao testar com `adb shell uiautomator dump`: enquanto ele roda, o Android silencia os outros serviços de acessibilidade, e o leitor não vê a tela.

## Administração

Painel no mesmo padrão do [Ervo](https://github.com/mastof/ervo): fica num **caminho secreto** definido em `ADMIN_PATH` no `.env` (não existe `/admin`; sem a variável, tudo responde 404). Login próprio, separado do dos motoristas: sessão de 12 h em cookie `HttpOnly`, senha de 12+ caracteres, **verificação em duas etapas obrigatória** (cada código entra uma vez só), limite de tentativas e lista de IPs opcional em `ADMIN_IPS`.

```powershell
pnpm criar-admin seu@email.com "Seu Nome"   # de novo = senha provisória nova; com PGlite, servidor parado e FORCAR=1
```

- **Painel:** contas, novas e ativas, Pro, corridas e preços da semana, denúncias, erros abertos e crashes em 24 h.
- **Contas:** busca e filtros; dar ou tirar Pro por cortesia, mandar código de senha, bloquear (derruba as sessões), anotação interna e excluir (exige digitar o e-mail; preços e avaliações ficam, sem nome).
- **Erros do app:** agrupados pelo mesmo ponto do código, com versão, aparelho, pilha e o print. Resolvido volta a abrir sozinho se acontecer de novo.
- **Moderação**, **Administradores** e **Registro** de todas as ações, inclusive login que falhou e quem abriu um print.

**Relatório de erro automático** (`erros/RelatorioErros.kt`): quando o app fecha sozinho ou dá um erro inesperado, ele guarda a pilha, a aba, a versão e o aparelho, mais um print **da janela do próprio Corrida Certa**, e manda quando houver internet. Erro de rede não vira relatório, e o mesmo erro não repete em 10 minutos. O print pode ser desligado em Perfil › Configuração › Relatório de erros.

## Tecnologias

- **App:** Kotlin, Jetpack Compose, MapLibre, WorkManager, ML Kit (texto, no aparelho) e Play Billing.
- **Servidor:** Node.js 22, Fastify, zod e Postgres (PGlite no desenvolvimento), com testes no Vitest.
- **Dados abertos:** ANP (cadastro e levantamento de preços), OpenStreetMap, OSRM e Nominatim.
- **Vídeo de apresentação:** HTML, CSS e JavaScript renderizados quadro a quadro com Playwright e ffmpeg, narração pela voz neural da Microsoft (pasta [`video/`](video/)).

## Comandos

| Comando (em `backend/`) | Uso |
| --- | --- |
| `pnpm dev` | Sobe a API em http://localhost:3000. |
| `pnpm test` | Roda os testes do servidor. |
| `pnpm typecheck` | Confere os tipos do TypeScript. |
| `pnpm migrate` | Aplica as migrações do banco. |
| `pnpm job:weekly` | ANP, OpenStreetMap, Google (se houver chave) e pontos por inatividade. |
| `pnpm job:osm` | Só a localização dos postos pelo OpenStreetMap. |
| `pnpm job:enderecos [limite]` | Lugar pelo endereço para os postos da ANP com preço e sem lugar (Nominatim, 1 por segundo). |
| `pnpm area:add "Nome" lat lng raio` | Cadastra uma região para o OpenStreetMap e o Google. |
| `pnpm criar-admin email "Nome"` | Cria administrador do painel (ou gera senha provisória nova). |

| Comando (em `android/`) | Uso |
| --- | --- |
| `.\gradlew.bat assembleDebug` | Gera o app de debug. |
| `.\gradlew.bat testDebugUnitTest lintDebug` | Testes de unidade e lint. |

## Estrutura do projeto

```text
android/                     App Android (Kotlin + Compose)
  app/src/main/java/.../dados/        regras e contas (custo, extrato, leitores, importar, Pro)
  app/src/main/java/.../tela/         leitor da tela (acessibilidade)
  app/src/main/java/.../notificacoes/ leitor dos avisos e aviso da oferta
  app/src/main/java/.../ui/           telas, tema e componentes
backend/                     API, banco e jobs
  src/domain/                regras (validação, preços, avaliações, planos, 2FA)
  src/services/              banco e serviços (postos, contas, corridas, erros, administração)
  src/importers/             ANP, OpenStreetMap e Google Places
  src/admin/painel/          painel de administração (servido só no caminho secreto)
  migrations/                esquema do banco em SQL numerado
design/tokens.css            cores, tipo e espaço (fonte única do visual)
video/                       vídeo de apresentação do app
DESIGN.md · ESCOPO.md        sistema de design e escopo do produto
```

Ficam fora do Git: `.env`, `.data/` (banco PGlite), `android/local.properties` e `CREDENCIAIS-LOCAIS.md` (contas de teste do servidor local).

## Dados e segurança

- **Local primeiro:** custo do veículo, turnos e abastecimentos ficam no celular. O servidor guarda o que é colaborativo (postos, preços, votos e avaliações), a conta e o extrato.
- **O leitor da tela só lê, nunca age:** recebe eventos só dos apps de plataforma, não toca na tela, não aceita corrida e não manda o texto da tela para lugar nenhum.
- **O print de erro é só do Corrida Certa** e pode ser desligado. Os relatórios ficam 90 dias.
- Senhas com scrypt, limite de tentativas no login, no código de senha e no cadastro, versão da sessão que derruba tokens antigos, e painel com caminho secreto, 2FA e registro de ações.
- **Ainda falta:** detecção de GPS falso. Os limites de tentativa ficam em memória e valem para uma instância só do servidor.

Achou uma falha de segurança? Por favor, não abra uma issue pública: mande uma mensagem direta em [@Rakiidan](https://x.com/Rakiidan).

## Pendências e próximos passos

- **Mapeamento de combustíveis do Google:** o Google não documenta qual `FuelType` é gasolina comum, aditivada, etanol, S10 ou GNV no Brasil. O mapeamento em [`fuel.ts`](backend/src/domain/fuel.ts) é uma suposição; confira com respostas reais antes de confiar.
- **Postos sem coordenadas:** o posto da ANP sem par no OpenStreetMap ou no Google ganha lugar pelo endereço (`pnpm job:enderecos`, Nominatim, 1 posto por segundo). O que ainda ficar sem lugar não aparece na busca até alguém da comunidade marcar o pino.
- **Formatos reais das plataformas:** as telas de oferta, os avisos e os pacotes de dados ainda precisam ser conferidos com motoristas.

### Roadmap

1. ✅ Base de postos e preços (ANP, OpenStreetMap, Google opcional e comunidade)
2. ✅ App Android: mapa de postos, detalhe, informar e conferir preço
3. ✅ Custo real por km e o "compensa desviar?"
4. ✅ Extrato de corridas e Ganhos: lucro líquido, meta, turnos e relatório do mês
5. ✅ Sinal da oferta pela tela (beta) e registro automático da corrida aceita
6. ✅ Freemium com assinatura pela Google Play
7. Teste fechado com motoristas em São Paulo e lançamento na loja
8. Termômetro de demanda por região

## Projeto

O Corrida Certa é desenvolvido por **mastof** ([@Rakiidan](https://x.com/Rakiidan) no X), o mesmo autor do [Ervo](https://github.com/mastof/ervo).

### Créditos

- Preços e cadastro de postos: **ANP** (dados abertos, levantamento semanal de preços).
- Mapa e localização: © colaboradores do [OpenStreetMap](https://www.openstreetmap.org/copyright), vetores do [OpenFreeMap](https://openfreemap.org) e [MapLibre](https://maplibre.org).
- Rotas e endereços: [OSRM](https://project-osrm.org/) e [Nominatim](https://nominatim.org/).
- Fontes Archivo e Public Sans, sob a SIL Open Font License ([`android/licencas-fontes/`](android/licencas-fontes/)).
- Ícones no estilo [Lucide](https://lucide.dev) (ISC); os três ícones do sinal foram desenhados para o projeto.

## Bugs e sugestões

**Achou um bug?** Abra uma [issue](../../issues) contando o que aconteceu, o celular e, se der, como repetir. Se o app fechou sozinho, o relatório de erro provavelmente já chegou, mas a sua descrição ajuda muito.

**Tem uma ideia ou rodou com o app e quer contar como foi?** Também é por issue, ou me chama no X, [@Rakiidan](https://x.com/Rakiidan). Motorista que topar testar as telas reais das plataformas ajuda o projeto inteiro.

## 📜 Licença

**MIT**: use, estude, modifique e redistribua, inclusive comercialmente, mantendo o aviso de copyright.

© mastof. Os dados e as bibliotecas de terceiros mantêm as próprias licenças (ANP, OpenStreetMap/ODbL, fontes OFL).
