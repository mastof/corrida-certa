# Ficha da loja (Google Play)

Textos para colar em **Crescimento › Presença na loja › Ficha principal da loja**, idioma **Português (Brasil)**. As imagens estão nesta pasta (`icone-512.png`, `destaque-1024x500.png` e `print-1.png` a `print-5.png`).

Regras da Play que estes textos seguem: sem emoji, sem "melhor", "nº 1" ou preço no título, sem depoimento e sem repetir palavra-chave. Os nomes das plataformas aparecem só para dizer com o que o app funciona, com o aviso de que ele não é ligado a elas.

## Nome do app (até 30 caracteres)

```
Corrida Certa
```

## Descrição curta (até 80 caracteres)

```
Quanto sobra em cada corrida: custo do carro por km e o posto mais barato perto
```

## Descrição completa (até 4.000 caracteres)

```
Você vê quanto a corrida paga, mas não vê quanto ela custa. O Corrida Certa faz essa conta para quem dirige ou entrega por aplicativo: desconta o combustível e o desgaste do seu veículo e mostra quanto sobra de verdade no bolso.

CUSTO REAL DO SEU VEÍCULO
Conte o que você usa (carro ou moto, gasolina, etanol, GNV ou elétrico), quanto ele faz por litro e o que você paga de manutenção, seguro, IPVA e parcela. O app calcula o custo por km e mostra a conta linha por linha, sem número mágico.

EXTRATO DAS SUAS CORRIDAS
Registre cada corrida em segundos: valor, km e minutos. Corrida particular também, marcando o ponto A e o ponto B no mapa. Cada uma ganha um sinal (compensou, ficou perto ou não compensou) pela sua própria regra de quanto uma corrida boa paga por km.

GANHOS E META
Veja o lucro do dia, da semana e do mês, já sem o custo do veículo. Defina uma meta por dia e acompanhe quanto falta.

COMBUSTÍVEL MAIS BARATO PERTO
Mapa com os postos num raio de 3 km e o preço de cada combustível. Os preços de referência vêm do levantamento público de preços da ANP (Agência Nacional do Petróleo) e são atualizados pelos próprios motoristas, que informam e conferem o preço da bomba. Cada preço mostra a fonte e há quantos dias foi visto. No posto, o app ainda diz se compensa desviar até ele.

LEMBRETES DE MANUTENÇÃO
Troca de óleo, pneus e revisão pelo hodômetro, para não ser pego de surpresa.

CORRIDA CERTA PRO (assinatura opcional, 7 dias grátis)
- Sinal da oferta pela tela: quando a oferta aparece no app da Uber, 99, iFood ou inDrive, chega um aviso dizendo se ela compensa, antes de você aceitar. O app só lê os números da oferta; ele nunca toca na tela e nunca aceita nem recusa corridas por você. A decisão é sempre sua.
- Corridas pelos avisos: pega o valor das corridas nos avisos de corrida concluída, sem digitar.
- Importar extrato: traz as corridas do pacote de dados da plataforma ou de um print da tela de ganhos.
- PDF e planilha do mês, histórico completo, metas de semana e mês e lucro por hora online.

O que é grátis continua grátis para sempre, sem anúncio.

PRIVACIDADE
A leitura da tela e dos avisos é opcional, acontece no seu celular e só funciona nos apps das plataformas. Seus dados não são vendidos. Você pode apagar suas corridas e a sua conta quando quiser, pelo próprio app.

O Corrida Certa não é ligado à Uber, 99, iFood, inDrive nem a nenhuma outra plataforma. Os nomes aparecem só para indicar com quais apps ele funciona.

FONTE DOS PREÇOS
Os preços de referência vêm do Levantamento de Preços de Combustíveis da ANP, publicado em: https://www.gov.br/anp/pt-br/assuntos/precos-e-defesa-da-concorrencia/precos/levantamento-de-precos-de-combustiveis-ultimas-semanas-pesquisadas

O Corrida Certa não é um app do governo, não é ligado à ANP e não representa nenhum órgão público. Os preços informados pelos motoristas não são oficiais.
```

## Outros campos

| Campo | Valor |
|---|---|
| Categoria | Mapas e navegação (alternativa: Auto e veículos) |
| Tags | Transporte, Mapas, Finanças pessoais (escolha as que a Play oferecer perto disso) |
| E-mail de contato | harrissonpintor@gmail.com |
| Site | (opcional) a página do repositório no GitHub |
| Política de privacidade | `https://<servidor>/privacidade` |
| Ícone | `icone-512.png` (512×512, PNG) |
| Recurso gráfico (destaque) | `destaque-1024x500.png` (1024×500, sem transparência) |
| Capturas de tela do celular | `print-1.png` a `print-5.png` (1080×1920) |

## Notas da versão (teste interno)

```
Primeira versão de teste: custo por km do veículo, extrato de corridas, ganhos e meta, mapa de postos com preços da ANP e da comunidade. O Pro está liberado nesta versão de teste.
```

## Acesso ao app (Política › Conteúdo do app › Acesso ao app)

Marque "Todas ou algumas funcionalidades do app estão restritas" e adicione uma instrução:

- **Nome:** Conta de teste
- **Nome de usuário e senha:** os da conta do revisor (ficam no `CREDENCIAIS-LOCAIS.md`, fora do Git)
- **Instruções:**

```
Na primeira tela, toque em "Já tenho conta · Entrar" e use o e-mail e a senha informados. Se o app pedir a configuração do veículo, os valores sugeridos servem. As funções Pro estão liberadas nesta versão de teste. A leitura da tela (acessibilidade) é opcional: Perfil › Registro de corridas › Sinal pela tela; para ver o aviso sem dirigir, use "Simular uma oferta" na mesma tela.
```

## Refazer as imagens

`gerar-imagens.cjs` monta o ícone, o destaque e os prints a partir de capturas do app (1080×2340, nomes `t1-mapa.png` a `t5-veiculo.png`):

```
node docs/play-store/gerar-imagens.cjs video <pasta das capturas> android/app/src/main/res/font docs/play-store
```

Usa o Playwright do projeto do vídeo com o Microsoft Edge do Windows.
