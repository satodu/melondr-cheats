<p align="center">
  <img src="logo/logo-512.png" width="160" alt="Logo melonDS Cheats">
</p>

# melonDS Cheats

App Android para quem joga Nintendo DS com o **melonDS** e usa ROM com tradução (ou qualquer ROM cujo ID não bate com o banco de cheats).

## Problema que resolve

O melonDS só mostra cheats de um jogo se o **ID** do arquivo de cheats bater com o da sua ROM. Quando a ROM é uma tradução, o ID muda, e os cheats do banco original não aparecem. Trocar o ID à mão, código por código, é trabalhoso.

Este app lê o `cheats.xml` (banco no formato usado pelo melonDS Android), calcula o ID da sua ROM do mesmo jeito que o melonDS e exporta os cheats que você escolher já com o ID certo.

## Como usar

1. Baixe o `cheats.xml` de um banco de cheats de NDS (não está incluído aqui). Banco usado como referência: [DeadSkullzJr's NDS(i) Cheat Databases](https://gbatemp.net/threads/deadskullzjrs-nds-i-cheat-databases.488711/), no GBAtemp.
2. Abra o app e toque em **1. Escolher cheats.xml**.
3. Toque em **2. Escolher ROM** e escolha o `.nds`.
4. Confira a linha `CRC` e a lista de jogos que apareceu.
5. Marque os cheats que quer e toque em **3. Exportar selecionados**, ou em **Exportar todos**.
6. O arquivo sai em `Download/melonDS-cheats/`.
7. No melonDS: menu de cheats → **Import Cheats** → escolha o arquivo exportado.

Cada importação **substitui** a anterior no melonDS. Para adicionar cheats novos, exporte de novo e importe o arquivo novo.

## Limitações

- Cheats de outra região ou versão podem ter endereços diferentes da sua ROM. Podem não funcionar ou travar o jogo. Teste um de cada vez.
- Cheats que não estão dentro de uma pasta no banco original vão para a pasta **"Sem pasta"** no arquivo exportado, porque o melonDS só lê cheats dentro de pastas.
- O app não traz nenhum banco de cheats nem ROM. Você usa os seus arquivos.

## Como funciona o ID

O melonDS Android identifica a ROM por:
- código do jogo (4 caracteres, bytes 0x0C a 0x0F do cabeçalho);
- CRC32 dos primeiros 0x200 bytes do cabeçalho, sem a inversão final do zlib, em hex maiúsculo de 8 dígitos.

O app faz o mesmo cálculo. O ID exportado fica `CODIGO CRC`, por exemplo `YQUJ 3DD1F350`.

## Compilar

Requer Android SDK (API 36), JDK 17 e Gradle. Crie um `local.properties` com `sdk.dir=/caminho/do/sdk` e rode:

```bash
gradle assembleDebug
```

O APK fica em `app/build/outputs/apk/debug/`.

## Licença

Licença ainda não definida. Os bancos de cheats e as ROMs têm autores e licenças próprios e não fazem parte deste repositório.
