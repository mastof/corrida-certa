# Teste interno na Google Play

Passo a passo para colocar o Corrida Certa no **teste interno** da Play, para até 100 pessoas instalarem pela Play Store. Instalado pela Play, o app não cai no bloqueio do Play Protect para apps baixados por link (que bloqueia quem declara leitura da tela ou das notificações).

O arquivo enviado é o `.aab` da variante `interno`: pacote definitivo `app.corridacerta`, Pro liberado e captura das telas ligada (modo teste), servidor da VPS.

## O que já está pronto

- **Arquivo:** `android/app/build/outputs/bundle/interno/app-interno.aab`, gerado com:

  ```
  cd android
  ./gradlew bundleInterno
  ```

- **Chave de envio:** `~/.corrida-certa/upload.jks` e a senha em `~/.corrida-certa/keystore.properties`, fora do Git. **Faça uma cópia desses dois arquivos** (pendrive, gerenciador de senhas). Com a assinatura do app pela Play ligada, uma chave de envio perdida pode ser trocada pelo suporte da Play, mas isso leva dias.
- **Versão:** o `versionCode` é o número de commits do Git, então cada envio novo precisa de pelo menos um commit novo.
- **Páginas exigidas pela Play:** política de privacidade em `/privacidade` e exclusão de conta em `/conta/apagar` no servidor. Antes de enviar, preencha `LEGAL_RESPONSAVEL`, `LEGAL_DOCUMENTO` e `LEGAL_EMAIL` no `.env` do servidor (senão as páginas mostram "[preencher]").

## 1. Conta de desenvolvedor

1. Entre em [play.google.com/console](https://play.google.com/console) com a conta Google que vai ser a dona do app.
2. Escolha **conta pessoal** (ou de organização, se tiver CNPJ e D-U-N-S).
3. Pague a taxa única de US$ 25 e faça a verificação de identidade que a Play pede (documento com foto). A verificação pode levar alguns dias.

## 2. Criar o app

1. **Criar app** › nome **Corrida Certa** › idioma padrão **Português (Brasil)** › **App** › **Gratuito**.
2. Aceite as declarações das políticas e das leis de exportação dos EUA.

## 3. Conteúdo do app (menu Política › Conteúdo do app)

A Play costuma pedir estes itens antes de liberar qualquer lançamento, inclusive o teste interno.

| Item | Resposta |
|---|---|
| Política de privacidade | `https://<servidor>/privacidade` |
| Anúncios | Não tem anúncios |
| Acesso ao app | Precisa de login: informe uma conta de teste criada no servidor (e-mail e senha) para o revisor |
| Classificação do conteúdo | Questionário: categoria "Utilitário/produtividade", sem violência, sem conteúdo sensível; tem interação entre usuários (avaliações e comentários de postos) |
| Público-alvo | 18 anos ou mais |
| App de notícias | Não |
| Apps governamentais | Não |
| Recursos financeiros | Não oferece serviços financeiros |
| Saúde | Não |
| Segurança dos dados | Veja a seção 4 |
| Exclusão de conta | Sim, dentro do app (Perfil › Apagar minha conta) e pela web em `https://<servidor>/conta/apagar` |
| Permissões: serviço de acessibilidade | Veja a seção 5 |

## 4. Segurança dos dados

- **O app coleta dados?** Sim. **Criptografados em trânsito?** Sim (HTTPS). **A pessoa pode pedir para apagar?** Sim.
- **Compartilhamento com terceiros:** nenhum (hospedagem, e-mail e Google Play são prestadores de serviço, que a Play não conta como compartilhamento).

| Tipo de dado (Play) | Coletado | Obrigatório | Para quê |
|---|---|---|---|
| Endereço de e-mail | Sim | Obrigatório | Gerenciamento da conta |
| Nome | Sim | Opcional | Funcionalidade do app (aparece nas avaliações e nos preços) |
| Fotos | Sim | Opcional | Funcionalidade do app (foto do perfil) |
| Local exato | Sim | Opcional | Funcionalidade do app e prevenção de fraude (só ao informar ou conferir preço no posto) |
| Outras informações financeiras | Sim | Obrigatório para registrar corridas | Funcionalidade do app (valores das corridas) |
| Outras ações no app | Sim | Obrigatório | Funcionalidade do app (corridas, veículo) |
| Mensagens no app: outras mensagens no app | Sim | Opcional | Funcionalidade do app (comentários nas avaliações de postos) |
| Registros de falhas e Diagnóstico | Sim | Automático | Análises (relatório de erro; print só se a pessoa ligar) |
| Outros conteúdos gerados pelo usuário | Sim | Opcional | Funcionalidade do app (preços e avaliações) |

O texto lido da tela e dos avisos das plataformas é processado no celular e não é coletado (só a corrida que a pessoa confirma vai para a conta, e ela já está em "Outras informações financeiras").

## 5. Declaração do serviço de acessibilidade

A Play pede a declaração para apps que usam a API de acessibilidade sem serem ferramentas de acessibilidade. Respostas sugeridas:

- **O app é uma ferramenta de acessibilidade?** Não (`isAccessibilityTool` não está declarado).
- **Funcionalidade principal que usa a API:**

  > O Corrida Certa ajuda motoristas de aplicativo a saber se uma oferta de corrida compensa. Com a permissão ligada pela pessoa, o serviço lê na tela os números da oferta (valor, distância e minutos) mostrados pelos apps da Uber, 99, iFood e inDrive e avisa, por notificação, se ela compensa pelo custo do veículo. O serviço só recebe eventos desses quatro apps, nunca toca na tela, nunca aceita nem recusa corridas e não desenha por cima de outros apps. O texto é processado no celular; só a corrida que a pessoa confirma é salva na conta.

- **Divulgação em destaque e consentimento:** a tela "Sinal pela tela" (Perfil › Registro de corridas) explica o que é lido, que nada sai do celular, e só então leva às configurações de acessibilidade do Android, onde a pessoa liga o serviço.
- **Vídeo:** a Play costuma pedir um link (YouTube não listado ou Google Drive) mostrando a explicação no app, a pessoa ligando o serviço e o aviso aparecendo numa oferta. Dá para gravar com o simulador de oferta da versão de teste (Perfil › Registro de corridas › Sinal pela tela › Simular uma oferta).

A leitura de notificações (`NotificationListenerService`) não tem formulário próprio, mas a mesma lógica vale: a tela de "Corridas pelos avisos" explica e pede a permissão.

## 6. Teste interno

1. **Testar › Teste interno › Testadores:** crie uma lista com o e-mail da conta Google de cada pessoa (até 100).
2. **Versões › Criar nova versão:** aceite a **Assinatura de apps do Google Play** (a Play guarda a chave final; a nossa vira só a chave de envio).
3. Envie o `app-interno.aab`, dê um nome à versão (ex.: `0.1.0-interno (7)`) e escreva as notas da versão.
4. **Revisar versão › Iniciar lançamento para teste interno.**
5. Em **Testadores**, copie o **link de participação** e mande para as pessoas. Cada uma abre o link no celular, com a mesma conta Google da lista, aceita o convite e instala pela Play Store.

## 7. Atualizar

1. Faça o commit das mudanças (o `versionCode` sobe sozinho).
2. `./gradlew bundleInterno` e envie o novo `.aab` em **Teste interno › Criar nova versão**.
3. Quem já instalou recebe a atualização pela Play Store.
