# Vídeo de propaganda: roteiro e prompts para o Gemini (Veo)

Propaganda de **32 segundos** em **4 cenas de 8 segundos**, que é o tamanho de cada vídeo que o Veo gera de uma vez. Formato **16:9** para YouTube e para a ficha da Play. Para Reels, TikTok e Status, gere de novo com **9:16** (veja o fim deste arquivo).

As pessoas são **personagens inventados**, com cara de gente real. Não use o rosto de ninguém de verdade sem autorização por escrito.

## Referências

Na pasta `referencias/`:

| Arquivo | Para quê |
|---|---|
| `rafael.png` | O personagem principal, para manter o mesmo rosto em todas as cenas |
| `app-1-postos.png`, `app-2-corridas.png`, `app-3-ganhos.png` | Telas reais do app, para colocar por cima da tela do celular no editor |
| `cartao-final.png`, `icone.png` | Fechamento do vídeo |

As imagens de primeiro quadro de cada cena (`cena1-oferta.png`, `cena2-posto.png`, `cena3-casa.png`, `camila.png`) ainda não existem. Gere no próprio Gemini com os prompts da seção "Imagens para gerar no Gemini", sempre anexando `rafael.png` nas cenas dele. Elas são opcionais: sem elas, o Veo cria a cena só pelo texto e pela foto do Rafael.

## Imagens para gerar no Gemini

No Gemini, peça **Criar imagem**, anexe `rafael.png` (menos na da Camila) e cole o prompt. Salve com o nome indicado.

**`cena1-oferta.png`**

```
Using the attached photo only for the man's face, hair, beard, navy polo shirt, wristwatch and silver sedan (same person), create a new photorealistic cinematic still from inside the car, shot from the back seat between the front seats, 16:9 horizontal. Night in São Paulo, the car is stopped at a red light, rain drops on the windshield, red traffic light and orange streetlights blurred outside. On the right, a smartphone in a dashboard air-vent mount glows; on its screen a small dark notification card shows a big green thumbs-up icon. He has both hands on the steering wheel, head turned slightly toward the phone, a relieved little smile. Cool phone glow on his face, shallow depth of field, natural TV-commercial realism, subtle film grain. No logos, no brand names, no readable text.
```

**`cena2-posto.png`**

```
Using the attached photo only for the man's face, hair, beard, navy polo shirt, wristwatch and silver sedan (same person), create a new photorealistic cinematic still, 16:9 horizontal: blue hour at an unbranded Brazilian gas station with a plain white and grey canopy and warm lights. He stands next to his parked silver sedan holding his phone at chest height; the screen shows a dark map with small yellow pins. An attendant in a plain grey uniform fills the tank in the background. He looks up toward a blank price sign with a small satisfied smile. Medium-wide shot, natural TV-commercial realism, subtle film grain. No logos, no brand names, no readable text.
```

**`cena3-casa.png`**

```
Using the attached photo only for the man's face, hair, beard, navy polo shirt and wristwatch (same person), create a new photorealistic cinematic still, 16:9 horizontal: late night in a simple, cozy Brazilian apartment kitchen with a warm pendant lamp. He sits at a small wooden table after work and shows his phone to his wife, a fictional Brazilian woman in her early 30s with curly hair tied up and a plain t-shirt, who leans over his shoulder after placing a cup of coffee in front of him. The phone shows one big bright number on a dark background. They smile at each other, relieved. Their young daughter in pajamas peeks from the doorway in soft focus. Warm tungsten light, shallow depth of field, intimate TV-commercial realism. No logos, no brand names, no readable text.
```

**`camila.png`** (sem anexar foto)

```
A photorealistic cinematic still, 16:9 horizontal: sunny daytime on a tree-lined São Paulo street. A fictional Brazilian rideshare driver, late 20s, light brown skin, long dark wavy hair in a low ponytail, small gold hoop earrings, mustard yellow t-shirt, sits in the driver's seat of a dark grey hatchback parked by the curb with the engine off. The window is open; she glances at a phone in a dashboard mount, then looks toward the camera with a confident smile and a small thumbs-up. Medium shot through the open window, warm natural daylight, soft street bokeh, natural TV-commercial realism. No logos, no brand names, no readable text.
```

## Como usar no Gemini

1. Abra o Gemini, escolha **Vídeo** (Veo) e envie **uma cena por vez**.
2. Em cada cena, anexe as imagens de referência indicadas (pasta `referencias/`). A imagem do personagem (`rafael.png`) vai em **todas**, para ele ter a mesma cara do início ao fim.
3. Cole o prompt da cena **em inglês**, como está aqui. O Veo entende melhor em inglês, e as falas continuam em português porque estão entre aspas e marcadas como *Brazilian Portuguese*.
4. Gere 2 ou 3 versões de cada cena e fique com a melhor.
5. Junte as 4 cenas num editor (CapCut, por exemplo) e coloque o **cartão final** (`referencias/cartao-final.png`) nos últimos 3 segundos.

**Telas do celular:** o Veo inventa letras e números na tela do celular. Para mostrar o app de verdade, coloque os prints (`referencias/app-*.png`) por cima da tela do celular no editor. Também dá para fazer cortes rápidos de tela cheia com eles.

## Regras para não ter problema com a Play nem com as plataformas

- **Sem logo** da Uber, 99, iFood ou inDrive, sem as cores dessas marcas e sem o nome delas na fala. Diga "o app de corrida" ou "a plataforma".
- **O motorista sempre aceita a corrida com o dedo dele.** O app só avisa. Nunca mostre o app aceitando sozinho.
- **Sem promessa de ganho** ("ganhe R$ 500 a mais"). Fale de **saber** quanto sobra, não de ganhar mais.
- **Sem celular na mão dirigindo.** O celular fica no suporte do painel, e ele só mexe com o carro parado.

## Personagem

**Rafael**, 35 anos, motorista de aplicativo em São Paulo: pele morena, cabelo escuro curto e cacheado, barba curta aparada, camisa polo azul-marinho, relógio simples, sedã prata. Calmo, cansado mas bem-humorado.

Bloco para repetir em todas as cenas:

```
Main character (same person in every scene, use the attached reference "rafael.png" for his face and look): Rafael, a fictional Brazilian rideshare driver, about 35, warm brown skin, short dark curly hair, neatly trimmed short beard, navy blue polo shirt, simple wristwatch, drives a clean silver compact sedan.
```

## Cena 1 (0–8 s): a oferta

**Referências:** `rafael.png`, `cena1-oferta.png` (primeiro quadro).

```
Cinematic, photorealistic TV commercial shot, 8 seconds, 16:9.

Main character (same person in every scene, use the attached reference "rafael.png" for his face and look): Rafael, a fictional Brazilian rideshare driver, about 35, warm brown skin, short dark curly hair, neatly trimmed short beard, navy blue polo shirt, simple wristwatch, drives a clean silver compact sedan.

Night in São Paulo. Rafael is stopped at a red light, both hands on the steering wheel. A smartphone in a dashboard mount lights up with a new ride offer. A small notification card slides down on the phone with a big green thumbs-up icon. Rafael glances at it, relaxes his shoulders, nods slightly and smiles, then taps "accept" on the phone with one finger while the car is still stopped.

Camera: starts on a close-up of the phone in the mount, then racks focus to Rafael's face. Slow, smooth push-in.
Light: cool glow of the phone on his face, warm orange streetlights and red traffic light reflections on a wet windshield.
Sound: soft city ambience, turn-signal ticking, a gentle notification chime.
Voice-over (male, calm, friendly, Brazilian Portuguese): "Toda oferta parece boa... até você fazer a conta."

No logos, no brand names, no readable text on the phone screen, no on-screen captions.
```

## Cena 2 (8–16 s): o combustível

**Referências:** `rafael.png`, `cena2-posto.png`.

```
Cinematic, photorealistic TV commercial shot, 8 seconds, 16:9.

Main character (same person in every scene, use the attached reference "rafael.png" for his face and look): Rafael, a fictional Brazilian rideshare driver, about 35, warm brown skin, short dark curly hair, neatly trimmed short beard, navy blue polo shirt, simple wristwatch, drives a clean silver compact sedan.

Early evening at an unbranded Brazilian gas station with a plain white and grey canopy. Rafael stands next to his parked silver sedan while an attendant in a plain grey uniform fills the tank. Rafael looks at his phone showing a dark map with small yellow price pins, then looks up at the price sign and gives a small satisfied nod, as if confirming he picked the cheapest station nearby.

Camera: wide establishing shot of the station, then a medium shot of Rafael with the phone, gentle handheld feel.
Light: blue-hour sky, warm canopy lights, reflections on the car paint.
Sound: fuel pump hum, distant traffic.
Voice-over (male, calm, friendly, Brazilian Portuguese): "O Corrida Certa mostra o posto mais barato perto de você... e se compensa desviar até ele."

No logos or brand names on the station, pumps, uniform or car. No readable text on the phone screen. No on-screen captions.
```

## Cena 3 (16–24 s): quanto sobrou

**Referências:** `rafael.png`, `cena3-casa.png`.

```
Cinematic, photorealistic TV commercial shot, 8 seconds, 16:9.

Main character (same person in every scene, use the attached reference "rafael.png" for his face and look): Rafael, a fictional Brazilian rideshare driver, about 35, warm brown skin, short dark curly hair, neatly trimmed short beard, navy blue polo shirt, simple wristwatch, drives a clean silver compact sedan.

Late night, a simple and cozy Brazilian apartment kitchen. Rafael has just arrived home and sits at the small table. His wife (fictional, early 30s, curly hair tied up, wearing a t-shirt) puts a cup of coffee in front of him and leans over his shoulder. He shows her his phone; the screen shows a big number on a dark background. They look at each other and smile, relieved. Their young daughter in pajamas peeks from the doorway.

Camera: medium shot across the table, slow dolly in, shallow depth of field.
Light: warm tungsten pendant lamp, soft and intimate.
Sound: quiet kitchen ambience, a spoon in the cup.
Voice-over (male, calm, friendly, Brazilian Portuguese): "No fim do dia, você sabe quanto sobrou de verdade, já sem o custo do carro."

No logos, no brand names, no readable text on the phone screen, no on-screen captions.
```

## Cena 4 (24–32 s): outros motoristas e fechamento

**Referências:** `camila.png` (opcional).

```
Cinematic, photorealistic TV commercial shot, 8 seconds, 16:9.

Character (use the attached reference "camila.png" for her face and look): Camila, a fictional Brazilian rideshare driver, late 20s, light brown skin, long dark wavy hair in a low ponytail, small gold earrings, wearing a mustard yellow t-shirt, drives a dark grey hatchback.

Daytime on a sunny São Paulo street. Camila is parked by the curb with the engine off, checking her phone in the dashboard mount. She sees a notification, smiles confidently and gives a small thumbs-up to the camera through the open window. She then starts the car and pulls away into traffic.

Camera: medium shot through the open driver window, then the camera stays still as the car drives out of frame, leaving the street in soft focus for the final second (space for the end card).
Light: bright natural daylight, warm tones.
Sound: upbeat light acoustic music rising, street ambience.
Voice-over (male, calm, friendly, Brazilian Portuguese): "Corrida Certa. Você decide, sabendo quanto sobra. Baixe grátis no Google Play."

No logos, no brand names, no readable text on the phone screen, no on-screen captions.
```

## Cartão final (últimos 3 s, no editor)

Use `cartao-final.png` (a arte de destaque da loja) com a frase **"Baixe grátis no Google Play"** embaixo. Se for colocar o selo oficial "Disponível no Google Play", baixe-o da página de selos da Google e siga as regras de uso dela.

## Versão vertical (9:16)

Troque `16:9` por `9:16` no começo de cada prompt e acrescente:

```
Vertical 9:16 framing for mobile, keep faces and the phone in the center third of the frame.
```

## Trilha e narração

- **Música:** acústica leve, otimista, sem letra, de biblioteca livre (YouTube Audio Library ou a do CapCut).
- **Narração:** se a voz do Veo variar entre as cenas, gere o vídeo sem a fala ("No voice-over") e grave a narração inteira de uma vez, com o texto abaixo.

```
Toda oferta parece boa... até você fazer a conta.
O Corrida Certa mostra o posto mais barato perto de você, e se compensa desviar até ele.
No fim do dia, você sabe quanto sobrou de verdade, já sem o custo do carro.
Corrida Certa. Você decide, sabendo quanto sobra. Baixe grátis no Google Play.
```
