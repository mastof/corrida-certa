# Corrida Certa (nome provisório)

App open source e freemium (grátis, com um plano Pro por assinatura para a automação; ver [ESCOPO.md](ESCOPO.md), M-E) para **motoristas de aplicativo e entregadores**: saber se a corrida compensa, controlar o custo real do veículo e achar combustível barato por perto.

Este repositório começa pelo **módulo de combustível**: uma base de postos e preços atualizada toda semana com dados da **ANP**, do **OpenStreetMap** (localização, grátis) e, opcionalmente, do **Google Places**, que os próprios motoristas corrigem e validam, no estilo Waze.

## Como funciona

```
          toda semana                                  o tempo todo
┌─────────────────────────────┐            ┌──────────────────────────────────┐
│ ANP – cadastro (~46 mil)    │──┐         │ Motorista reporta preço / posto  │
│ ANP – preços (4 semanas)    │──┤   base  │ Outros confirmam ou negam        │
│ OpenStreetMap – localização │──┼──► de   │ Reputação define o peso do voto  │
│ Google Places (opcional)    │──┘ postos  │                                  │
└─────────────────────────────┘            └──────────────────────────────────┘
                                     │
                     GET /v1/stations/nearby → preço mais recente + fonte + idade
```

### Fontes de preço

| Fonte | Frequência | Vale por | Observação |
|---|---|---|---|
| Comunidade (confirmado) | tempo real | 7 dias | precisa de validação (abaixo) |
| Google Places `fuelOptions` | semanal | 14 dias | opcional, só nas regiões em `areas` (custo) |
| ANP – levantamento de preços | semanal | 30 dias | amostra: nem todo posto é pesquisado |

O preço exibido é a observação **válida mais recente**. Em empate de horário, a ordem é comunidade, depois Google, depois ANP. A API sempre devolve a fonte e a data, para o app mostrar "R$ 6,09 · informado por motoristas há 2 h".

### Validação colaborativa (estilo Waze)

Regras em [`backend/src/domain/rules.ts`](backend/src/domain/rules.ts):

- **Tem que estar no posto:** para reportar ou votar, o GPS precisa estar a até **300 m**.
- **Score:** a contribuição começa com o peso do autor. Cada voto soma ou subtrai o peso de quem votou.
  - Confirma com **score ≥ 3**.
  - Rejeita com **score ≤ −2**.
- **Peso por reputação:** suspeito 0,5 · novato 1 · colaborador 1,5 · confiável 2.
  - Usuários confiáveis têm o preço confirmado na hora.
- **Preço suspeito** (mais de 25% de diferença do preço atual do posto ou da mediana da cidade): exige **score ≥ 5** e nunca é confirmado automaticamente.
- **Preço absurdo** (fora da faixa de cada combustível): recusado na hora.
- **Reporte igual** (±R$ 0,02) de outra pessoa vira **voto de confirmação**. Reporte diferente não conta como voto contra, porque o preço pode ter mudado de verdade.
- **Reputação:**
  - autor confirmado: +10
  - autor rejeitado: −15
  - votou com a maioria: +2
  - votou contra a maioria: −2
  - **inatividade:** depois de 30 dias sem informar, conferir (votar) ou avaliar posto, −5 por semana inteira parado. Nunca leva abaixo de 0 (ninguém vira suspeito por sumir). Qualquer participação zera a contagem. Aplicado pelo job semanal (`pnpm job:inatividade` roda só essa parte, e pode rodar várias vezes sem cobrar em dobro).
- **Expiração:** preço pendente expira em 48 h; mudança de posto, em 14 dias.
- **Limite:** 30 contribuições por usuário a cada 24 h.

Tipos de contribuição:
- `price`: preço de um combustível
- `station_location`: corrigir o pino do posto
- `station_closed`: posto fechou
- `new_station`: posto que não existe na base

### Localização dos postos (OSM, Google × ANP)

O cadastro da ANP **não tem coordenadas**. A fonte gratuita é o **OpenStreetMap** (Overpass, postos `amenity=fuel` nas regiões de `areas`), ligado à ANP por CNPJ (quando a tag existe), CEP + número + nome, ou rua + número na mesma cidade. Posto que só o OSM conhecia é fundido ao da ANP quando o par aparece. O cadastro da ANP perde o zero da frente do CEP ("04532-000" vira "4532000"); o importador completa.

Com o Google (opcional): A localização vem do Google, e cada lugar do Google é ligado ao posto da ANP pelo **CEP**, depois pelo **número** e pela **semelhança do nome**. Em caso de ambiguidade, o vínculo não é feito. Uma localização corrigida pela comunidade sempre tem prioridade sobre a do Google.

## Rodando

Requisitos: Node 22+ e pnpm. O Docker é opcional.

```powershell
cd backend
pnpm install
copy .env.example .env   # preencha APP_SECRET (e GOOGLE_MAPS_API_KEY se tiver)
```

Banco: escolha **um** dos dois.

- **Sem Docker:** use `DATABASE_URL=pglite:./.data/pglite` no `.env`. É um Postgres embutido, bom para desenvolvimento.
- **Com Docker:** rode `docker compose up -d` e use a `DATABASE_URL` do exemplo.

```powershell
pnpm migrate
pnpm area:add "Paulista" -23.5646 -46.6527 3000   # região que o Google vai cobrir
pnpm job:weekly                                    # ANP + OpenStreetMap (+ Google, se houver chave)
pnpm job:osm                                       # só a localização dos postos (OSM)
pnpm dev                                           # API em http://localhost:3000
pnpm test
```

Agendamento sugerido:
- `pnpm job:weekly` toda segunda às 05:00 (a ANP publica as atualizações na sexta).
- A perda por inatividade já roda dentro do `job:weekly`.
- **Dentro do servidor**, sem agendar nada: de hora em hora expira as pendências e apaga os relatórios de erro (e prints) com mais de 90 dias; uma vez por dia, com a Play configurada, confere de novo as assinaturas ativas (pega reembolso e revogação) e reconhece as compras que ficaram sem reconhecimento. `pnpm job:expire` continua existindo para quem usa Postgres.

Pode ser feito por cron, GitHub Actions ou pelo agendador do seu provedor.

**PGlite é um processo só.** A pasta do PGlite só pode ser aberta por um processo de cada vez: com o servidor no ar, um job (`pnpm job:*`, `pnpm migrate`, `pnpm criar-admin`) abriria o mesmo banco junto e poderia corrompê-lo. Por isso, com `DATABASE_URL=pglite:...`, os jobs se recusam a rodar e explicam o motivo. Para rodar: **pare o servidor** e use `FORCAR=1` (PowerShell: `$env:FORCAR=1; pnpm job:weekly`). O servidor aplica as migrações sozinho ao subir. Em produção, use Postgres.

**Atrás de proxy (Caddy/nginx):** `TRUST_PROXY` recebe o endereço do proxy (ex.: `127.0.0.1`; vários com vírgula, aceita rede como `10.0.0.0/8`) ou quantos proxies há na frente (`1`). Só o `X-Forwarded-For` que chega desses endereços vale; `true` é recusado, porque com ele qualquer um escolheria o próprio IP e furaria os limites de tentativa e o `ADMIN_IPS`. Use também `HOST=127.0.0.1` para o servidor só escutar o proxy.

### Custo do Google

O campo `fuelOptions` é cobrado no SKU **Nearby Search Enterprise + Atmosphere**, o mais caro da Places API. Por isso o job:
- só consulta as regiões cadastradas em `areas` (as mesmas do OSM);
- para quando atinge `GOOGLE_MAX_REQUESTS_PER_RUN` (padrão: 200);
- subdivide a área só quando uma busca volta cheia (20 resultados).

Confira o preço atual na página de preços da Google Maps Platform antes de aumentar o limite.

## App Android

Pasta [`android/`](android/): Kotlin + Jetpack Compose, minSdk 26, compileSdk 37.
Visual definido em [`DESIGN.md`](DESIGN.md); as cores do app espelham
[`design/tokens.css`](design/tokens.css), e o teste `TokensTest` quebra se os dois
divergirem.

Requisitos: JDK 21 e Android SDK (plataforma 37, build-tools 37). Pode ser o do
Android Studio. Crie `android/local.properties` com `sdk.dir=<caminho do SDK>`.

```powershell
cd android
.\gradlew.bat assembleDebug testDebugUnitTest
```

Mapa: MapLibre com os vetores gratuitos do OpenFreeMap e estilo próprio feito dos tokens; crédito "© OpenMapTiles © OpenStreetMap" sempre visível.

Custo do veículo (Perfil › Configuração): perfil, uma ou mais energias (gasolina, etanol, diesel, GNV e elétrico, cada uma na sua unidade; regras em `dados/Energia.kt`, testes em `EnergiaTest`), consumo, manutenção, custos do mês e abastecimentos
ficam **só no celular** (SharedPreferences); as contas estão em
[`dados/Veiculo.kt`](android/app/src/main/java/app/corridacerta/dados/Veiculo.kt), com testes em `VeiculoTest`.
O "compensa desviar?" do detalhe do posto usa esse custo por km e a distância **pela rua**
do [OSRM](https://project-osrm.org/) (servidor público de demonstração, `router.project-osrm.org`:
recebe só as coordenadas de você e dos dois postos; para lançar, use um OSRM próprio em
`RotasOsrm(base = ...)`). Sem resposta, a conta usa linha reta e diz isso na tela.

Corrida particular (sem aplicativo): em Registrar corrida › "Particular", a busca de endereço usa o
[Nominatim](https://nominatim.org/) do OpenStreetMap (`dados/Enderecos.kt`: espera a pessoa parar de digitar,
mínimo de 3 letras, só Brasil, User-Agent do app; recebe o texto digitado e a região aproximada) e a rota de A
até B usa o serviço `route` do OSRM. Os dois servidores públicos são para uso leve; para lançar, use instâncias
próprias (`NominatimGeocodificador(base = ...)`, `RotasOsrm(base = ...)`). Testes em `ParticularTest`.

Ganhos (aba Ganhos): lucro líquido do período, meta (por dia, semana ou mês), turnos e planilha do mês saem do
extrato de corridas; as contas estão em `dados/Ganhos.kt` (testes em `GanhosTest`). Os turnos ficam só no celular.
O PDF do mês é desenhado com o `PdfDocument` do Android (`ui/telas/ganhos/PdfMes.kt`), sem biblioteca extra; os números vêm de
`dados/RelatorioMes.kt` (testes em `RelatorioTest`).

Sinal da oferta pela tela (beta): `tela/LeitorTela.kt` é um serviço de acessibilidade que só recebe eventos dos pacotes da Uber, 99, iFood e inDrive (`res/xml/leitor_tela.xml`), lê o texto da oferta e só avisa (notificação "Essa corrida compensa / deve ser avaliada / não compensa", com os ícones de `res/drawable/sinal_*.xml`); se em seguida aparecer a tela de "indo buscar", salva a corrida direto no extrato (sem conta ou internet, vai para "a conferir"). Ele nunca toca na tela nem desenha por cima do app da plataforma. As regras de leitura ficam em `dados/LeitorOfertas.kt` (testes em `OfertasTest`). No app de debug, Perfil › Registro de corridas › Sinal pela tela › "Simular uma oferta" abre uma tela no formato de oferta (com "Aceitar" e a tela de "Encontro com…") para testar. Atenção ao testar com `adb shell uiautomator dump`: enquanto ele roda, o Android silencia os outros serviços de acessibilidade, e o leitor não vê a tela. A Play Store exige justificativa para serviços de acessibilidade: a ficha da loja precisa explicar o uso. Cada oferta também gera um aviso do Android (`notificacoes/AvisoOferta.kt`, canal "Sinal da oferta"), que chega com o app fechado; o mesmo aviso sai quando a oferta vem pela notificação da plataforma.

Calibrar com ofertas reais: em Sinal pela tela › "Ajudar a calibrar a leitura", o modo de captura guarda as telas das plataformas sem nomes nem endereços (`dados/Captura.kt`, testes em `CapturaTest`; arquivo em `tela/Capturas.kt`). Um motorista roda um dia, exporta o .txt e manda; cada linha traz os textos da tela e o que o leitor entendeu, para ajustar `LeitorOfertas`.

Bateria: nada roda o tempo todo. Os dois leitores (acessibilidade e notificações) são serviços que o próprio Android acorda só quando há evento dos apps de plataforma; não há serviço em primeiro plano, GPS em segundo plano nem consulta periódica à internet. O lembrete de manutenção é um trabalho diário do WorkManager que espera bateria boa.

Importar extrato: Perfil › Registro de corridas › Importar extrato. `dados/Importar.kt` lê o pacote de dados da plataforma (ZIP) ou qualquer CSV achando as colunas pelo sentido, e o texto de um print da tela de ganhos; `dados/LerPrint.kt` usa o ML Kit (reconhecimento de texto com o modelo embutido, sem internet) e junta os pedaços em linhas. A tela (`ui/telas/corridas/TelaImportar.kt`) mostra a prévia sem as repetidas; as corridas com km vão para o extrato com origem "importada" e as sem km para "a conferir". Testes em `ImportarTest`. Para testar no emulador: `adb push planilha.csv /sdcard/Download/` e `adb push print.png /sdcard/Pictures/`.

Corridas pelas notificações: `notificacoes/LeitorNotificacoes.kt` (NotificationListenerService) só olha os
apps escolhidos em Perfil › Configuração › Registro de corridas; as regras de leitura estão em
`dados/LeitorCorridas.kt` (testes em `LeitorTest`). No app de debug, avisos postados pelo adb também são
lidos, para testar sem os apps das plataformas:

```powershell
adb shell cmd notification post -S bigtext -t "Viagem concluída" teste1 "Você ganhou R$ 24,90 · 8,4 km · 22 min"
```

Lembretes de manutenção: WorkManager checa uma vez por dia (e logo depois de salvar o veículo)
e notifica óleo, pneus e revisão a 500 km do prazo e quando passa. Pede a permissão de
notificação só quando há um lembrete configurado.

Contas de teste do backend local (motorista e administrador do painel) ficam em `CREDENCIAIS-LOCAIS.md`, que não vai para o Git.

Recuperar a senha: `POST /v1/auth/forgot` manda um código de 6 dígitos (vale 15 minutos e 5 tentativas; pedir de novo vence o anterior) e `POST /v1/auth/reset` troca a senha com o código. Trocar a senha aumenta a versão da sessão e **derruba os tokens dos outros celulares**. O projeto não escolhe provedor de e-mail: em produção, configure `MAIL_WEBHOOK_URL` (e, se precisar, `MAIL_WEBHOOK_TOKEN`) com qualquer serviço que receba `{ to, subject, text }` por POST; com `NODE_ENV=production` e sem isso, o pedido responde 503. Em desenvolvimento, o código aparece no log do servidor. Login, pedido de código e troca têm limite de tentativas (em memória, para uma instância só).

No emulador, o app de debug fala com o backend local em `http://10.0.2.2:3000`
(rode `pnpm dev` na pasta `backend`). Fontes Archivo e Public Sans sob licença OFL
([`android/licencas-fontes/`](android/licencas-fontes/)).

## API

Autenticação: o app cria a conta com e-mail e senha (`POST /v1/auth/register`) ou entra (`POST /v1/auth/login`) e recebe um `token`, que vai no header `Authorization: Bearer <token>`. Com um token anônimo antigo no header, o registro liga e-mail e senha ao mesmo usuário. Senha guardada com scrypt e sal. Nome e foto são opcionais.

| Método | Rota | O que faz |
|---|---|---|
| POST | `/v1/users` | cria usuário anônimo (legado; o app agora usa conta). Limite: 10 por hora por IP e 300 por hora no total |
| POST | `/v1/auth/register` | `{ "email", "password" }` (8+ caracteres) → `{ user, email, token }`. Com token anônimo, a versão da sessão sobe: o token anônimo deixa de valer e vale o `token` da resposta. E-mail já cadastrado → 409 `email_taken`; limite de 5 tentativas por e-mail a cada 15 min e 20 por IP por hora |
| POST | `/v1/auth/login` | `{ "email", "password" }` → `{ user, email, token }` |
| POST | `/v1/auth/forgot` | `{ "email" }` → 202 (igual exista ou não a conta); manda o código por e-mail |
| POST | `/v1/auth/reset` | `{ "email", "code", "password" }` → `{ user, email, token }`; derruba os outros tokens |
| GET/PUT | `/v1/me/vehicle` | configuração do veículo (JSON do app, até 32 KB) |
| GET | `/v1/rides?from&to` | corridas do período (ISO-8601) → `{ rides, limitedFrom, hidden }`. Sem Pro, o período começa no máximo no 1º dia do mês retrasado (00:00 de Brasília: o mês atual e os 2 anteriores); `limitedFrom` diz desde quando cortou e `hidden` (`{ count, amount }`) o que ficou de fora; com Pro ou sem corte, os dois vêm `null` |
| PUT | `/v1/rides/:id` | grava ou corrige a corrida (id uuid do app; reenviar não duplica) |
| DELETE | `/v1/rides/:id` | apaga a corrida |
| GET | `/v1/me` | nome, foto, reputação, nível, peso do voto e `inactivity` (última atividade, quando perde os próximos pontos) |
| PATCH | `/v1/me` | `{ "name": "Ana Lima" }` (2 a 40 letras, sem link nem @; `null` remove) |
| PUT | `/v1/me/photo` | foto crua (`image/jpeg`, `png` ou `webp`, até 300 KB; o app manda 256×256) |
| DELETE | `/v1/me/photo` | remove a foto |
| GET | `/v1/users/:id/photo` | serve a foto (cache de 1 dia; a URL muda quando a foto muda) |
| GET | `/v1/stations/nearby?lat&lng&radius=3000&fuel=GASOLINA&sort=price` | postos próximos com preços e reportes pendentes |
| GET | `/v1/stations/:id` | detalhes, preço por fonte, pendências e **resumo das avaliações** (`rating`) |
| GET | `/v1/stations/:id/reviews?limit&offset` | todos os comentários do posto |
| POST | `/v1/stations/:id/reviews` | `{ "rating": 1-5, "tags": [...], "comment": "...", "position": {lat,lng} }` |
| POST | `/v1/reviews/:id/reports` | denuncia um comentário (com 3 pessoas, ele some). Pede conta com e-mail (403 `account_required`) |
| POST | `/v1/contributions` | reportar (ver tipos acima) |
| POST | `/v1/contributions/:id/votes` | `{ "vote": 1 \| -1, "position": {lat,lng} }`. Pede conta com e-mail (403 `account_required`; o reporte igual que vira voto também) |
| GET | `/v1/contributions/nearby?lat&lng` | pendências por perto para o app perguntar "confere?" |

**Avaliação de posto** (regras em [`backend/src/domain/avaliacoes.ts`](backend/src/domain/avaliacoes.ts)):
- Só avalia quem está no posto (até 300 m).
- Uma avaliação por motorista por posto, que pode ser refeita depois de 30 dias.
- Itens: `pix`, `calibrador`, `banheiro`, `agua_cafe`, `seguro_noite`, `atendimento_rapido`.
- Comentário de até 280 letras.
- Denúncia de 3 pessoas diferentes esconde o comentário.

**Quem informou**: preços da comunidade (`prices.*`, `pendingReports[]` e `/v1/contributions/nearby`) trazem `author: { id, name, level, photoUrl }`. Nome e foto são opcionais e somem se o usuário for bloqueado; preço da ANP ou do Google vem com `author: null`.

Exemplo de reporte de preço:

```json
POST /v1/contributions
{ "kind": "price", "stationId": 123, "fuel": "GASOLINA", "price": 6.09,
  "position": { "lat": -23.5646, "lng": -46.6527 } }
```

Combustíveis: `GASOLINA`, `GASOLINA_ADITIVADA`, `ETANOL`, `DIESEL`, `DIESEL_S10`, `GNV`.

## Pendências conhecidas

- **Mapeamento de combustíveis do Google no Brasil:** o Google não documenta qual `FuelType` corresponde a gasolina comum, aditivada, etanol, S10 ou GNV. O mapeamento em [`fuel.ts`](backend/src/domain/fuel.ts) é uma suposição; confira com respostas reais de postos brasileiros antes de confiar.
- **Postos da ANP sem par no Google** ficam sem coordenadas e não aparecem na busca. Próximo passo: geocodificar por CEP ou deixar a comunidade posicionar o pino.
- Ainda falta detecção de GPS falso. Os limites por IP (cadastro, conta anônima, login, código de senha, relatórios de erro com cota de 10 MB por IP por dia) ficam em memória: valem para uma instância só do servidor.

## Roadmap

1. ✅ Base de postos e preços (ANP + OpenStreetMap + Google opcional + comunidade)
2. ✅ App Android (Kotlin): mapa de postos, detalhe, informar e confirmar preço
3. ✅ Custo real por km do veículo e o cálculo "compensa desviar até o posto?"
4. ✅ Extrato de corridas e aba Ganhos: lucro líquido, meta, turnos, por plataforma e planilha do mês
5. Overlay de corrida (R$/km e R$/hora líquidos) e termômetro de região

## Freemium (Pro)

Grátis: combustível, custo do veículo, extrato à mão, ganhos e meta por dia. **Pro** (assinatura Google Play, `corrida_certa_pro`, planos `mensal` R$ 9,90 e `anual` R$ 79,90, oferta `teste-7-dias`): sinal pela tela, corridas pelos avisos, importar, PDF/CSV, metas separadas e turnos. A Google fica com 15%: os preços, a taxa e o líquido estão em `backend/src/domain/planos.ts` (e `dados/Pro.kt` no app).

- App: `dados/Pro.kt` (situação, recursos, avisos), `assinatura/Assinatura.kt` (Play Billing 7), `ui/telas/pro/` (tela com as guias Grátis/Pro, alerta de recurso, aviso do fim). O app guarda a última resposta do servidor e vale offline por até 7 dias.
- Servidor: `POST /v1/billing/play` confere a compra na API Play Developer com a conta de serviço (`GOOGLE_PLAY_SERVICE_ACCOUNT`, o JSON ou o caminho do arquivo), libera o Pro até o fim do período e reconhece a compra (sem isso a Google devolve o dinheiro em 3 dias; se a Google falhar, a reverificação diária tenta de novo). O mesmo token nunca fica em duas contas, nem com dois pedidos ao mesmo tempo. Se a compra vier com `obfuscatedExternalAccountId`, ele precisa ser o sha256 (hex) do id da conta; compras sem ele são aceitas. "Em teste" segue a fase da oferta da Google (`offerPhase.freeTrial`) e some quando vira pago. Uma vez por dia o servidor confere de novo as assinaturas ativas e tira o Pro de quem pediu reembolso ou teve a compra revogada. Sem a conta de serviço, assinar responde "indisponível".
- Para testar a compra: crie o produto no Play Console, publique o app numa faixa de teste interno e use uma conta de teste de licença (a Play cobra de mentira). No emulador sem Play Store o botão explica que a assinatura não está disponível. Pro de cortesia sai pelo painel de administração.

## Administração e relatórios de erro

**Painel de administração** (mesmo padrão do painel do Ervo): fica num caminho secreto definido em `ADMIN_PATH` no `.env` (não existe `/admin`; sem a variável o painel fica desligado e tudo responde 404). Login próprio, separado do dos motoristas: sessão de 12 h em cookie `HttpOnly`/`SameSite=Strict`, senha de 12+ caracteres, **verificação em duas etapas obrigatória** (código de 6 dígitos do Google Authenticator, Authy etc.; cada código entra uma vez só), limite de tentativas e opção de restringir por IP com `ADMIN_IPS`. O primeiro administrador é criado no servidor, com o servidor parado se o banco for PGlite: `pnpm criar-admin email@exemplo.com "Nome"` (rodar de novo gera nova senha provisória; com PGlite, `FORCAR=1` com o servidor parado). Arquivos em `backend/src/admin/painel/`, rotas em `backend/src/api/admin.ts`.

- **Painel**: contas, novas em 7/30 dias, ativas em 7 dias, Pro, corridas e preços da semana, denúncias, erros abertos e crashes em 24 h; gráficos de 30 dias
- **Contas**: busca e filtros (ativas, Pro, bloqueadas, sem conta); por conta: criada, último acesso, pontos, contagens de corridas, preços, avaliações e erros. Ações: dar ou tirar Pro por cortesia (a cortesia fica separada da assinatura da Play: uma não apaga a outra, e vale a que durar mais), mandar código de senha (em produção, sem `MAIL_WEBHOOK_URL`, responde indisponível), bloquear (derruba as sessões), anotação interna e excluir (exige digitar o e-mail; apaga e-mail, senha, nome, foto, veículo, corridas, relatórios de erro com os prints, assinaturas e o lugar de onde a pessoa informou; preços e avaliações ficam sem nome)
- **Erros do app**: agrupados pelo mesmo ponto do código, com ocorrências, pessoas, versão, aparelho, pilha e **print da tela do app**; resolver (volta a abrir sozinho se acontecer de novo) e apagar
- **Moderação**: avaliações de posto denunciadas; ocultar ou manter (a ocultada pelo administrador continua oculta se o autor refizer a avaliação)
- **Administradores** (novo, senha provisória, zerar 2FA, desativar) e **Registro** de todas as ações, inclusive login que falhou e quem viu um print
- O painel **não mostra valores de corrida, custo do veículo nem localização**: só dados da conta e contagens

**Relatório de erro automático** (`erros/RelatorioErros.kt`): quando o app fecha sozinho (crash) ou acontece um erro inesperado, guarda a exceção, a pilha, a tela (aba), a versão e o aparelho, mais um **print da janela do próprio Corrida Certa** (540 px, JPEG), e manda para `POST /v1/errors` quando há internet (WorkManager; o crash vai na próxima vez que o app abrir). Nunca tira print de outro app: o print sai da janela do Corrida Certa e só quando ela está na frente, então erros do leitor da tela e dos avisos vão sem print e sem o texto da plataforma. Erro de rede e recusa do servidor (4xx) não viram relatório, e o mesmo erro não repete em 10 minutos. Perfil › Configuração › Relatório de erros desliga o print. O servidor guarda 90 dias (limpa sozinho de hora em hora). No app de debug, Perfil › Configuração › "Testar relatório de erro" manda um erro de mentira; `adb shell am crash app.corridacerta` simula um crash.

## Licença

MIT
