# NoUI

NoUI é um launcher Android minimalista, feito em Java puro, sem Gradle e sem AndroidX.

Ele é uma extensão do ecossistema **JDev**: a mesma ideia de ambiente direto, leve e controlado pelo usuário, levada para o celular.

## O que ele faz

- Home separada em quadrados suaves e translúcidos, com cores extraídas do papel de parede.
- Status simples: carregando, Wi-Fi e bateria em pé com porcentagem.
- Relógio grosso, data completa e semana em quadradinhos, com o dia atual destacado.
- Barra de comando no rodapé, com prompt `>`, e uma gatinha discreta.
- Histórico clicável dos últimos comandos e aplicativos abertos; toque longo apaga só um item.
- Comando `limpar` para apagar histórico e saída.
- Lista de aplicativos só em texto, sem ícones e sem cartões.
- `nota` abre um JCode reduzido, só para anotações, com salvamento local automático.
- `ler` abre um modo de leitura calmo, em papel fosco e texto grande.
- `hora` e `data` respondem direto na home.
- Player discreto acima do comando: mostra se há música tocando no celular e pausa ou retoma com um toque. O nome da música de outros aplicativos não é exibido, porque o Android só entrega esse dado com acesso a notificações, e o NoUI não pede esse acesso.
- Sem internet e sem permissões desnecessárias: a única permissão é `ACCESS_NETWORK_STATE`, para o estado do Wi-Fi.

O teclado **Kmove** é um projeto separado, pensado para acompanhar o NoUI, e não faz parte deste repositório.

## Build

O build usa Java puro e as ferramentas do Android SDK diretamente:

```sh
./build.sh
```

A toolchain local fica fora do repositório. O script espera JDK 17, Android platform 34 e build-tools 34 em `./toolchain`, e gera a chave de debug localmente se ela ainda não existir.

## Estado

Versão atual: **v1.8** (`versionName 0.1.8`, `versionCode 12`).
