# Escopo · Corrida Certa

> Versão 0.2 · 06/12/2026 · status: **proposta para aprovação** · freemium definido em 06/12
> Decisões marcadas com ✅ já foram tomadas. As marcadas com ❓ ainda estão abertas (seção 10).

## 1. Em uma frase

App Android **freemium** e open source que mostra a motoristas de aplicativo e entregadores de moto **quanto eles realmente ganham**: se a corrida compensa, quanto custa cada km do veículo e onde abastecer mais barato perto, com preços validados pela própria comunidade.

## 2. Ficha (método cara-propria, passo 1)

- **O que é:** um copiloto financeiro de bolso para quem roda por aplicativo.
- **Para quem:** motorista de carro e entregador de moto. Usa o celular preso no suporte ou na mão, entre uma corrida e outra, com pressa, sol na tela de dia e escuro à noite. Desconfia de app que "rouba dados" e de número sem fonte.
- **O que ganha em 5 segundos:** "esta corrida dá R$ X de lucro de verdade" e "o posto mais barato perto está a Y m".
- **A ação que conta:** decidir. Aceitar ou recusar a corrida, e escolher onde abastecer.
- **A prova que existe:** preços oficiais da ANP (semanal), preços do Google, confirmações de outros motoristas e os próprios números do motorista (custo do veículo e ganhos). Nada de número inventado: sem dado, a tela diz "sem preço recente".

## 3. Decisões tomadas

| | Decisão | Por quê |
|---|---|---|
| ✅ | **Android nativo (Kotlin + Jetpack Compose)** | é o único caminho confiável para o overlay; a maioria do público usa Android |
| ✅ | **Carro e moto juntos** desde a v1 | o núcleo (custo/km, lucro líquido) é o mesmo; o perfil do veículo muda os padrões |
| ✅ | **MVP com 4 módulos**: combustível, custo do veículo, ganhos e metas, overlay | entregues em marcos, nessa ordem (seção 7), para o app ser útil desde o primeiro marco |
| ✅ | **Freemium** (decidido em 06/12, no lugar de "100% grátis + doações"): grátis com tudo o que faz a comunidade crescer e o básico do dinheiro; **Pro por assinatura** com a automação (seção 5, M-E) | os leitores de tela e de avisos precisam de manutenção contínua; quem economiza tempo com a automação paga por ela |
| ✅ | **Sem anúncios** em nenhum plano | o app é usado dirigindo e o público desconfia de app que "rouba dados"; SDK de anúncio rastreia |
| ✅ | **Código continua aberto (MIT)**, inclusive o Pro | a confiança do código aberto vale mais que a proteção; o Pro é liberado pela assinatura da Play Store, conferida no servidor |
| ✅ | **Conta com e-mail e senha** (decidido em 05/12, no lugar da conta anônima) | o extrato e o veículo ficam guardados e voltam ao trocar de celular; quem já usava sem conta liga e-mail e senha ao mesmo usuário e não perde os pontos |
| ✅ | **Dados financeiros ficam no celular** (local-first) | ganhos e custos são do motorista; o servidor só guarda o que é colaborativo (postos, preços, votos) |
| ✅ | **O app só sugere, nunca aceita corrida sozinho** | aceitar automaticamente viola os termos das plataformas e pode bloquear a conta do motorista |
| ✅ | **Design pelo método cara-propria** | mundo, tokens e `DESIGN.md` antes de qualquer tela (seção 8) |

Suposições, que valem até alguém mudar:
- Lançamento em **São Paulo capital**, porque concentra motoristas e tem boa cobertura da ANP e do Google.
- O nome **Corrida Certa** é definitivo (decidido em 06/12/2026). Antes de publicar na loja, falta registrar a marca no INPI.

## 4. Fora do escopo do MVP

- **iOS.** O iOS não permite overlay. Fica para depois, talvez só com combustível, custo e ganhos.
- **Aceitar ou recusar corrida automaticamente.** Nunca.
- **Ler dados do passageiro** (nome, foto, destino exato). O overlay lê só valor, distância e tempo da oferta.
- **Integração oficial com Uber, 99 ou iFood.** Não existe API pública para isso.
- **Termômetro de demanda por região.** Depende de muitos usuários mandando ofertas anônimas; entra na fase 2.
- **Anúncios** (em nenhum plano) e **login com redes sociais**.
- **Assessoria fiscal.** O app exporta relatórios, mas não calcula imposto nem substitui contador.

## 5. Módulos do MVP

### M-A · Combustível colaborativo
Backend **pronto e testado** (pasta `backend/`). Falta o app.

- Ver postos perto (mapa + lista), filtrar por combustível, ordenar por preço ou distância.
- Ver o detalhe do posto: preço por combustível, **fonte e idade** de cada preço e reportes pendentes.
- Informar preço, confirmar ou negar o preço de outro motorista, sugerir posto novo, pino errado ou posto fechado.
- "Compensa desviar?": a economia no tanque menos o custo do desvio, usando o custo/km do módulo M-B.
- **Avaliação e comentário do posto:** nota de 1 a 5, itens (aceita Pix, calibrador funciona, banheiro limpo, água e café, seguro à noite, atendimento rápido) e comentário de até 280 caracteres. Só avalia quem está no posto (300 m), uma vez a cada 30 dias por posto. Comentário passa por denúncia da comunidade.
- **Perfil com foto e nome** (opcionais): aparecem junto dos comentários e dos preços informados pela comunidade (pendentes e confirmados): no totem do posto ("por Ana Lima · Novato"), no "Confere?" e no aviso do mapa. Sem nome, aparece "um motorista" + nível; usuário bloqueado perde nome e foto. O próprio preço pendente aparece como "Seu preço … faltam N confirmações", sem o link de conferir.
- **Perda de pontos por inatividade**: 30 dias sem informar, conferir ou avaliar → −5 pontos por semana, até 0. O perfil avisa uma semana antes ("perde 5 pontos em N dias") e enquanto estiver perdendo; a tabela "Como somar pontos" mostra a regra.
- Regras de validação: as do backend (`backend/src/domain/rules.ts`), sem mudança.

**Pronto quando:** dá para achar o posto mais barato num raio de 3 km, informar um preço e vê-lo confirmado por outras 2 pessoas, tudo no celular.

### M-B · Custo real do veículo
- Perfil do veículo: carro ou moto, combustível, próprio, alugado ou financiado.
- **Consumo (km/l)**: informado à mão ou calculado pelos abastecimentos registrados (tanque cheio a tanque cheio).
- **Custos variáveis por km**: combustível (preço do M-A), óleo, pneus, revisão (cada um com custo e intervalo em km).
- **Custos fixos por mês**: aluguel ou parcela, seguro, IPVA e licenciamento rateados, plano de celular, depreciação (valor do veículo informado à mão).
- Resultado: **custo por km variável** (para decidir corrida e desvio) e **custo por km total** (para saber o lucro de verdade).
- Lembretes de manutenção pela quilometragem.

**Pronto quando:** com 5 minutos de cadastro, o motorista tem um custo/km que ele mesmo consegue conferir: o app mostra a conta, não só o número.

### M-C · Ganhos e metas
- Registro de ganhos por dia e por plataforma: à mão no começo, automático com o overlay (M-D).
- Km rodados e horas online (início e fim do turno).
- **Lucro líquido** do dia, da semana e do mês: ganhos menos o custo do M-B.
- Meta diária ou semanal **em lucro líquido**, com "faltam R$ X".
- Exportar CSV ou PDF do mês.

**Pronto quando:** no fim do turno, o motorista vê em uma tela quanto lucrou de verdade e quanto falta para a meta.

### M-D · Overlay de corrida (beta, opcional)
- Lê a oferta na tela do app da plataforma, **no próprio celular** (serviço de acessibilidade do Android): valor, distância até o embarque, distância e tempo da corrida.
- Mostra o semáforo **Compensa / Avaliar / Não compensa**, com lucro líquido, R$/km e R$/hora, pelas regras do motorista.
- Cor **e forma** mudam juntas no semáforo, para quem não distingue cores.
- Registra a oferta e se ela foi aceita, alimentando o M-C sem digitação.
- Começa por **uma plataforma** (a mais usada no lançamento) e depois expande. Cada plataforma tem seu "leitor", e os leitores ficam isolados e fáceis de atualizar quando o app deles mudar.
- Nada da tela sai do celular no MVP.

**Pronto quando:** em 20 ofertas reais seguidas, o semáforo aparece em menos de 1 s, lê os valores sem erro e não atrapalha o toque no app da plataforma.

### M-E · Plano Pro (freemium)

**Grátis para sempre**, sem limite de tempo:
- Combustível colaborativo inteiro: mapa, postos, preços, "Confere?", avaliações, perfil e níveis. Quanto mais gente, melhor a base: nada disso tem trava.
- Custo do veículo inteiro (vários combustíveis, elétrico, manutenção, "compensa desviar?") e os lembretes de manutenção.
- Extrato com registro à mão e corrida particular (A→B), com sinal em cada corrida.
- Ganhos do período (lucro líquido, por km, por plataforma) e **uma meta por dia** com "faltam R$ X".
- **Histórico dos últimos 3 meses** no extrato e em Ganhos.

**Pro** (assinatura):
- **Sinal da oferta pela tela**: aviso "compensa / deve ser avaliada / não compensa" e a corrida aceita entra sozinha no extrato; modo de captura para calibrar.
- **Corridas pelos avisos** das plataformas (notificações).
- **Importar extrato**: pacote de dados (ZIP/CSV) e print da tela de ganhos.
- **Relatórios**: PDF e planilha CSV do mês.
- **Histórico completo**, sem o limite de 3 meses.
- **Metas e turnos avançados**: metas separadas de semana e mês ("valor diferente") e turnos com lucro por hora online.

**Preço e cobrança:**
- Assinatura mensal e anual pela **Google Play Billing** (obrigatória para recurso digital vendido em app da Play Store), com **7 dias grátis** na primeira vez. Valor de partida: R$ 9,90/mês e R$ 79,90/ano (≈ 33% de desconto), a confirmar (seção 10).
- A Play Store fica com **15%** de toda assinatura (Apple, se um dia houver iOS: 15% no Small Business Program, 30% no 1º ano fora dele). O que chega, antes dos impostos da empresa: mensal R$ 9,90 → **R$ 8,42**; anual R$ 79,90 → **R$ 67,92** (R$ 5,66 por mês). As taxas e os preços ficam em um lugar só (`backend/src/domain/planos.ts`, espelhado em `dados/Pro.kt` no app), e o painel mostra a receita já líquida.
- O app confere a compra e o **servidor valida** com a Google (API Play Developer, avisos em tempo real da assinatura) e guarda o direito ao Pro na conta: vale em qualquer celular em que a pessoa entrar. Sem internet, vale o último estado conferido por até 7 dias.

**Regras de quando o Pro acaba** (fim da assinatura ou do teste):
- **Nenhum dado é apagado.** As corridas antigas ficam guardadas e voltam a aparecer se a pessoa assinar de novo.
- Os leitores (tela e avisos) param de rodar; o app avisa uma vez, com o que deixou de funcionar.
- Corridas que estavam em "a conferir" continuam lá para confirmar ou descartar.
- Metas separadas viram a meta por dia (a semana e o mês voltam a sair da conta).
- O extrato e Ganhos mostram só os últimos 3 meses; o resto aparece como "R$ X em N corridas guardadas · disponível no Pro", sem esconder que existe.

**Como mostrar o Pro (design):**
- Nunca no meio de uma decisão: nada de oferta no sinal, no mapa ou no "Confere?".
- O recurso Pro aparece no lugar de sempre, com o selo "Pro" (pílula com borda, sem amarelo); ao tocar, abre uma tela "Corrida Certa Pro" com o que libera, o preço e o teste de 7 dias.
- Uma tela de assinatura só, com a ação principal "Testar 7 dias grátis" (o único amarelo) e "Agora não" em linha. Sem contagem regressiva nem pressão.

**Pronto quando:** dá para assinar, cancelar e voltar a assinar pela Play Store (em teste interno, com contas de teste); o servidor sabe quem é Pro; os recursos Pro travam e destravam conforme a assinatura, sem perder dado.

## 6. Arquitetura (resumo)

| Camada | Escolha | Situação |
|---|---|---|
| App | Kotlin, Jetpack Compose, Room (banco local), WorkManager (tarefas) | a fazer |
| Mapa | MapLibre + vetores do OpenFreeMap (grátis, sem chave) | ✅ decidido no M1 |
| Leitura de cupom e placa | ML Kit (roda no celular, grátis) | fase posterior ao M-A básico |
| Backend | Node + Fastify + Postgres, jobs semanais ANP + Google | ✅ pronto, 26 testes |
| Hospedagem | ❓ opção grátis ou barata (seção 10) | a decidir |
| Privacidade | localização só para validar proximidade; dados financeiros no celular; sem dados pessoais | ✅ regra |

## 7. Marcos

Ordem pensada para entregar valor cedo e deixar o mais arriscado (overlay) por último, quando a base já existe.

| Marco | Entrega | Tamanho | Depende de |
|---|---|---|---|
| **M0 · Fundação** | `DESIGN.md` (cara-propria: mundo, tokens, estrutura de cada tela), novo design no canvas, esqueleto do app, conta anônima, backend no ar | M | aprovação deste escopo |
| **M1 · Combustível** | módulo M-A completo no app | M | M0 |
| **M2 · Custo do veículo** | módulo M-B, e o "compensa desviar?" passa a usar o custo real | M | M1 |
| **M3 · Ganhos e metas** | módulo M-C com registro manual | M | M2 |
| **M4 · Overlay beta** | módulo M-D para uma plataforma, registro automático no M-C | G | M2, M3 e a resposta da Play Store |
| **M5 · Freemium** | módulo M-E: Play Billing, validação no servidor, travas do Pro, tela de assinatura | M | M3, M4 e a conta de desenvolvedor da Play Store |
| **Lançamento** | teste fechado com motoristas reais em SP → loja | P | M1 a M3 e M5 (o teste fechado pode começar antes do M5, com todos no Pro) |

O app pode ir para teste com motoristas logo após o **M1**, já útil e já gerando preços na base.

### Situação do M0 (05/12/2026)

| Entrega | Situação |
|---|---|
| `DESIGN.md` + `design/tokens.css` (cara-propria) | ✅ feito |
| Telas no canvas, claro e escuro | ✅ 6 telas, verificadas em 360 e 390 px pela rotina da skill |
| Esqueleto do app Android (tema, moldura, 4 abas, conta anônima) | ✅ compila, 11 testes e lint sem problemas |
| App rodando num aparelho ou emulador | ✅ emulador Android 14: abas, temas claro/escuro, conta anônima criada no backend local, estado sem conexão e recuperação |
| Backend no ar | ⏳ adiado (decisão de 05/12): o app fala com o backend local; hospedagem ainda em aberto |

### Situação do M1 (05/12/2026)

| Entrega | Situação |
|---|---|
| Localização dos postos de graça | ✅ OpenStreetMap (Overpass) no job semanal, ligado à ANP por CNPJ, CEP + número ou rua + número na mesma cidade; reconcilia postos que só o OSM conhecia |
| Mapa de graça | ✅ MapLibre + vetores do OpenFreeMap, com estilo próprio feito dos tokens (asfalto/cimento) |
| Postos perto (mapa + mais barato + lista) | ✅ testado com dados reais da Av. Paulista: 50 postos, 9 com preço |
| Detalhe do posto (totem) | ✅ preço, fonte e idade por combustível; pendências para conferir |
| Informar preço | ✅ teclado da bomba; backend recusa a mais de 300 m e o app explica |
| Confere? (votar) | ✅ ciclo completo testado: 3 confirmações viram "Motoristas" no totem |
| Pino errado / posto fechou | ✅ no app (validado pela comunidade como no backend) |
| Posto novo pelo app | ⏳ falta (o backend já aceita) |
| "Compensa desviar?" | ✅ entregue no M2 (usa o custo por km do veículo) |
| Seu próprio reporte aparece com "conferir" | ✅ aparece como "Seu preço … faltam N confirmações" |
| Perfil igual ao design (foto, nome, rota de níveis) | ✅ no app, com edição; foto preparada no celular (256×256, sem metadados) |
| Avaliação e comentário de posto | ✅ backend + app: nota, itens, comentário, lista e denúncia; testado no emulador |

Números reais da primeira carga (área de 3 km na Paulista): 79 postos do OSM, 36 ligados à ANP, 10 com preço recente. A maioria fica "sem preço": é o espaço que a comunidade preenche.

### Revisão do app (05/12/2026)

Antes do M2, todas as telas foram revistas no emulador (claro e escuro) e todos os textos lidos um a um. Corrigido:
- concordância com o número ("1 ponto", "Falta 1 confirmação", "1 posto perto") e de gênero ("A gasolina está a", "Faz N dias que você não participa");
- títulos que são pergunta terminam em "?" (a moldura aceita o sinal);
- erros nunca mostram código HTTP nem resposta crua do servidor;
- GNV aparece "por m³";
- "Suspeito" não aparece para os outros (vira "Novato" em público);
- palavra solta no fim do título do "Confere?" (espaço que não quebra em "está a");
- textos de "marco 3/4" (roteiro interno) trocados por "em breve".

Ficou para depois: decidir se os textos falam também com motoboys ("motoristas" em todo lugar).

### Corridas · extrato (05/12/2026, adiantado do M3)

| Entrega | Situação |
|---|---|
| Boas-vindas, criar conta (e-mail + senha de 8+) e entrar | ✅ backend (scrypt com sal, mesma resposta para e-mail inexistente e senha errada) + app |
| Configuração em 6 etapas logo depois de criar a conta, com tela "pronta" | ✅ veículo, consumo, manutenção, custos do mês, uso, **plataformas e regra (R$/km)** |
| Configuração guardada na conta (volta ao entrar em outro celular) | ✅ testado limpando os dados do app e entrando de novo |
| Aba Corridas = extrato: Hoje/Semana/Mês, sobrou no bolso, por km, por hora, corridas por dia com sinal (círculo/quadrado/triângulo) e origem | ✅ |
| Registrar corrida à mão, com resultado na hora; corrigir e apagar | ✅ |
| Perfil › Configuração (veículo, registro, plataformas, manutenção, nome e foto, notificações, conta e sair) | ✅ o veículo saiu da aba Corridas e mora aqui |
| Registro pelas notificações | ✅ a pessoa escolhe os apps (Uber, 99, 99 Entregador, iFood… ou qualquer app instalado) e liga o acesso às notificações; aviso de corrida concluída com valor vira "a conferir" no extrato (Confirmar, Completar km, Descartar). Ofertas, chamadas e promoções são ignoradas; o mesmo aviso em 15 min não duplica. Os formatos reais dos avisos de cada plataforma ainda precisam ser conferidos com motoristas |
| Corrida particular (sem aplicativo) | ✅ plataforma "Particular": a pessoa marca A (endereço ou "usar onde estou") e B, o app calcula km e minutos pela rua (OSRM) e preenche os campos, que continuam editáveis; ela digita o valor recebido. Sem rota, estima em linha reta × 1,3 e avisa. O extrato guarda os km, não os endereços. **Ajustar no mapa**: tela cheia com o pino parado no meio, a pessoa arrasta o mapa até o lugar certo e o app mostra o nome da rua sob o pino |
| Sinal da oferta pela tela (M4, beta) | ✅ serviço de acessibilidade restrito aos pacotes da Uber, 99, iFood e inDrive: lê valor, km e minutos da oferta (`dados/LeitorOfertas.kt`, testes em `OfertasTest`) e **só avisa** (notificação do Android com o ícone do sinal: polegar para cima = compensa, mão aberta = avaliar, polegar para baixo = não compensa), com R$/km, quanto sobra e R$/hora pelo custo do veículo. O app nunca toca na tela nem aceita corrida. Também chega um **aviso do Android** ("Essa corrida compensa" / "deve ser avaliada" / "não compensa", silencioso, some em 1 min), com o app fechado: vem da leitura da tela e também dos avisos de oferta das plataformas (quando o acesso às notificações está ligado). **Bateria:** sem serviço fixo nem GPS em segundo plano; o leitor só acorda quando a tela de um app de plataforma muda, espera a tela assentar e lê uma vez; o lembrete diário só roda com bateria boa. Nada sai do celular. Os formatos reais de cada plataforma ainda precisam ser conferidos num celular com os apps; no app de debug há um simulador de oferta. **Corrida aceita entra sozinha no extrato**: quando, até 1 min depois da oferta, aparece a tela de depois de aceitar no app da plataforma ("Encontro com…", "A caminho", "Ir para a coleta"…), a corrida é salva no extrato (origem "pela tela") e o aviso vira "Corrida registrada no extrato". Sem conta ou sem internet, fica em "a conferir". O aviso de corrida concluída da mesma plataforma, logo depois, não duplica |
| Modo de captura (calibrar a leitura) | ✅ opcional, desligado por padrão: guarda no celular os textos das telas das plataformas com R$, km ou min, com nomes, ruas e bairros trocados por "•••" (só números, R$, unidades e palavras da oferta), mais o que o leitor entendeu; últimas 400 telas; a pessoa exporta um .txt e decide para quem manda, ou apaga |
| Meta de lucro | ✅ a pessoa diz quanto quer por dia e quantos dias roda por semana; a semana (dia × dias) e o mês (semana × 30/7) saem da conta. Opção "Valor diferente de meta diária/semanal/mensal" para escrever cada uma. A aba Ganhos mostra a meta do período escolhido (Hoje, Semana, Mês) |
| Valor como na maquininha | ✅ campos de R$ (valor da corrida, meta e custos do veículo): a vírgula fica parada e os dígitos entram pela direita (1 → 0,01; 12 → 0,12; 125 → 1,25) |
| Importar extrato | ✅ Perfil › Registro de corridas › Importar extrato, sem permissão nenhuma. **Arquivo:** o pacote de dados que a plataforma entrega a pedido (ZIP, o app usa a planilha com mais corridas) ou qualquer CSV; as colunas são achadas pelo sentido (data e hora, valor, distância em km, milhas ou metros, duração, situação), canceladas ficam de fora. **Print** da tela de ganhos: o texto é lido no celular (ML Kit, modelo embutido, a imagem não sai do aparelho); cada linha com hora e R$ vira corrida, km e minutos vêm da mesma linha ou das de baixo, datas ("04/12", "4 de dez") mudam o dia, linhas de total e bônus ficam de fora. Sempre com **prévia**: quantas, período, a lista, e as que já estão no extrato (mesma plataforma, mesmo valor, até 5 min) ou em "a conferir" saem. As com km entram no extrato (origem "importada", id derivado da corrida: importar de novo não duplica); as sem km vão para "a conferir" para completar o km. Os formatos reais do pacote de cada plataforma e das telas de ganhos ainda precisam ser conferidos com arquivos e prints de motoristas |
| Recuperar senha por e-mail | ✅ código de 6 dígitos no e-mail (15 min, 5 tentativas) e senha nova; o envio sai por um webhook configurável (`MAIL_WEBHOOK_URL`), sem provedor fixo; em desenvolvimento, o código vai para o log |
| Painel de administração | ✅ caminho secreto (`ADMIN_PATH`), login próprio com 2FA obrigatório, sessão de 12 h; painel, contas (Pro por cortesia, bloquear, excluir, anotação), erros do app, moderação de avaliações, administradores e registro de ações. Sem valores de corrida, custo ou localização |
| Relatório de erro automático | ✅ crash e erro inesperado vão sozinhos para o servidor com pilha, tela, versão, aparelho e print da tela do próprio app (nunca de outro app); 90 dias; o print pode ser desligado no Perfil |
| Freemium (M5) | ✅ no app: guias "Grátis" e "Pro", planos com o preço da Play Store, botão "Inscrever-se · 7 dias grátis", selo "Pro" nos recursos pagos, alerta ao tocar num recurso Pro, aviso uma vez quando o Pro acaba ou vai acabar sem renovação, "Gerenciar assinatura". Travados sem Pro: sinal pela tela, corridas pelos avisos, importar, PDF/CSV, metas separadas e turnos. No servidor: `POST /v1/billing/play` confere a compra com a Google (conta de serviço, `GOOGLE_PLAY_SERVICE_ACCOUNT`), reconhece e libera o Pro; a mesma assinatura não libera duas contas; `GET /v1/plans`; painel com receita líquida. ⏳ Falta: conta de desenvolvedor, produto `corrida_certa_pro` com planos `mensal`/`anual` e oferta `teste-7-dias` no Play Console, e a conta de serviço. O limite de 3 meses de histórico ainda não muda nada, porque o app só mostra o mês atual |
| Limite de tentativas de login e revogar sessão ao trocar a senha | ✅ login: 10 erros por e-mail ou 30 por IP em 15 min; código: 3 por e-mail em 15 min; trocar a senha derruba os outros celulares (versão da sessão no token) |

### Situação do M2 (05/12/2026)

| Entrega | Situação |
|---|---|
| Perfil do veículo (carro/moto, combustível, próprio/financiado/alugado) | ✅ no app; fica só no celular |
| Consumo informado ou calculado pelos abastecimentos (tanque cheio a tanque cheio) | ✅ |
| Preço do combustível: informado > último abastecimento > mediana dos postos perto (M-A) | ✅ |
| Custos por km: combustível, óleo, pneus, revisão | ✅ |
| Custos do mês: aluguel/parcela, seguro, IPVA e licenciamento, celular, depreciação | ✅ rateados pelos km do mês (informado ou estimado pelos abastecimentos) |
| A conta visível, linha por linha | ✅ cartão "A conta" no topo do prontuário |
| Lembretes de manutenção pela quilometragem | ✅ aviso no topo e **notificação do Android** (checagem diária + logo depois de salvar): uma vez a 500 km do prazo e outra quando passa; a quilometragem é estimada pela última leitura + km por mês |
| "Compensa desviar?" no detalhe do posto | ✅ economia no abastecimento − custo do desvio (ida e volta **pela rua**, via OSRM; sem resposta, linha reta) contra o posto com preço mais perto |
| Cadastro em etapas | ✅ 5 perguntas, uma por tela (veículo, consumo, manutenção, custos do mês, uso), com progresso e prévia do custo; valores comuns já preenchidos por tipo de veículo; depois, cada parte abre sozinha no "Corrigir" |
| Vários combustíveis e carro elétrico | ✅ marca todos que o veículo usa (flex, GNV, híbrido, elétrico); cada um com a sua unidade (km/l, km/m³, km/kWh) e o seu preço (por litro, m³ ou kWh); a primeira marcada entra no custo por km e dá para trocar. Elétrico: sem troca de óleo, revisão mais espaçada, tarifa média de R$ 0,95/kWh até a pessoa informar a sua; recargas registradas em kWh. Postos e mapa seguem só com combustível (não há fonte de eletropostos) |
| Botão "i" em cada aba | ✅ explica a tela: de onde vêm os números e o que fazer |

### Situação do M3 · Ganhos e metas (06/12/2026)

| Entrega | Situação |
|---|---|
| Lucro líquido do dia, da semana e do mês (ganhos − custo do M-B) | ✅ aba Ganhos, a partir do extrato de corridas |
| Meta em lucro líquido, por dia, semana ou mês, com "faltam R$ X" e barra | ✅ guardada junto com o veículo (vai para a conta) |
| Horas online (início e fim do turno) e lucro por hora online | ✅ botão "Começar turno" / "Encerrar turno"; os turnos ficam só no celular (120 dias) |
| Ganhos por plataforma | ✅ corridas, recebido e o que sobrou de cada uma |
| Km rodados no período | ✅ |
| Exportar o mês | ✅ **PDF** (A4, para imprimir ou mandar ao contador: lucro, números do mês, meta mensal, por plataforma, dia a dia e todas as corridas, com várias páginas se precisar) e **CSV** (";" e vírgula decimal, abre no Excel e no Google Planilhas), salvos onde a pessoa escolher |

Onde fica: a aba **Corridas** virou o prontuário do veículo, com o custo por km como título; o semáforo das corridas (M4) vai usar esse número.

## 8. Design (método cara-propria)

O design atual do canvas foi um **rascunho** e será refeito no M0. Ele tem sintomas que a skill reprova: azul padrão, estados saturados, Inter, listas de cards e a mesma forma em várias telas.

### Mundo proposto (a validar no M0)
- **Material:** asfalto e tinta de sinalização viária. Neutros puxados para o grafite seco no escuro e para o cimento claro no claro.
- **Luz:** borda de 1px, sem sombra decorativa. Tela de quem tem pressa é plana e de alto contraste.
- **Cor de ação:** **amarelo de faixa viária**, num tom sujo e nunca neon. É a única cor de clique. Os estados do semáforo usam tons sujos próprios e diferem também em claridade e forma.
- **Voz:** grotesca condensada de placa no título e nos números (com `tabular-nums`, como o visor da bomba) + grotesca legível no texto. O par exato sai no M0.
- **Temas:** claro (sol do meio-dia na tela) e escuro (noite), trocando junto com o sistema.
- **Travas:** sem vidro, sem gradiente, sem glow, sem emoji. Nada que imite o visual de Uber, 99 ou iFood.

### Moldura igual em toda tela
Sobrelinha curta em maiúsculas + título com ponto final + uma linha de subtítulo + controles à direita.

### Estrutura dominante de cada tela

| Tela | Estrutura dominante | Por quê |
|---|---|---|
| Combustível · início | **Mapa** | posto é coisa que tem lugar; a primeira pergunta é "onde?" |
| Detalhe do posto | **Totem de preços** (a placa do posto, combustível × preço × fonte) | espelha o objeto real que o motorista já sabe ler |
| Informar preço | **Número gigante** (visor da bomba) | a tela existe para digitar um número só |
| Confere? | **Pôster de decisão** | uma decisão por vez, respondida com um toque |
| Perfil | **Rota de níveis** (estrada com marcos de km) | progresso visível até "Confiável" |
| Custo do veículo | **Prontuário** (identidade do veículo + capítulos editáveis) | é um cadastro longo lido e corrigido no lugar |
| Ganhos | **Extrato** (por dia e mês, valor à direita) | é dinheiro e histórico |
| Meta do dia | **Número gigante** ("faltam R$ 85.") | responde uma pergunta numérica |
| Overlay | **Pôster de decisão** em miniatura | uma decisão em menos de 1 s |
| Regras do overlay | **Painel de controle** (permissões, plataforma lida, regras) | "está tudo ligado?" |

Telas vizinhas no fluxo nunca repetem a mesma estrutura.

### Verificação
Toda tela passa pela rotina da skill antes de ser dada como pronta: 360, 390 e 1440 px (este último para o painel web, se houver), claro e escuro, contraste AA, toque ≥ 44 px e a lista anti-IA.

## 9. Riscos

| Risco | Impacto | Como tratar |
|---|---|---|
| **Política da Play Store para o serviço de acessibilidade.** O Google exige declaração e justificativa, e pode recusar | alto no M-D | ❓ confirmar a política atual antes do M4; plano B: distribuir o overlay por GitHub/F-Droid e deixar a versão da loja sem ele |
| App da plataforma muda a tela e o leitor quebra | médio | leitores isolados por plataforma e versão, com testes a partir de prints reais, atualizados pela comunidade |
| Mapeamento de combustíveis do Google no Brasil está errado | médio | validar com uma chave real no M0, antes de ligar o Google em produção |
| Custo da API do Google cresce | médio | limite por execução (já existe), só regiões ativas, ANP + comunidade como base |
| Pouca gente informando preço no começo | médio | ANP como base desde o primeiro dia, pergunta "confere?" ao chegar no posto, lançamento concentrado em uma cidade |
| Gente compila o app aberto para ter o Pro de graça | baixo | aceito: quem faz isso é minoria e não é o público; o valor está na manutenção dos leitores e na base de preços, que vêm do servidor |
| Pro trava algo que a pessoa já usava e ela sente que perdeu | médio | nenhum dado é apagado; o que trava é dito com todas as letras; o grátis já resolve "quanto sobrou" |
| LGPD (localização) | médio | localização só no momento do reporte, arredondada; política de privacidade clara no app e no repositório |

## 10. Questões abertas

1. ✅ **Nome:** Corrida Certa, definitivo. Falta registrar a marca no INPI antes da loja.
2. ❓ **Hospedagem do backend:** opção grátis ou barata para Postgres + API + jobs semanais.
3. ✅ **Provedor de mapa:** OpenFreeMap (decidido no M1). Localização dos postos: OpenStreetMap.
4. ❓ **Primeira plataforma do overlay:** a mais usada pelos motoristas que testarem.
5. ❓ **Política da Play Store** para o serviço de acessibilidade (ver riscos).
6. ❓ **Metas de sucesso do teste fechado:** quantos motoristas e quantos preços confirmados por semana. Definir com dados do primeiro mês, sem chutar antes.
7. ❓ **Preço final do Pro:** partir de R$ 9,90/mês e R$ 79,90/ano e ajustar depois de ouvir os motoristas do teste fechado.
8. ❓ **Quem testar no fechado ganha Pro?** Sugestão: quem participar do teste ganha o primeiro ano de Pro.

## 11. Como medir se deu certo

- Postos de SP com preço de menos de 7 dias (cobertura da base).
- Preços confirmados pela comunidade por semana.
- Tempo de um reporte, do toque até a confirmação.
- Motoristas que voltam depois de 30 dias.
- Quem começa o teste de 7 dias e quantos continuam assinando depois de 1 e de 3 meses.
- Erros de leitura do overlay a cada 100 ofertas.

Os números-alvo serão definidos depois do primeiro mês de teste, com dados reais.
