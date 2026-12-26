# NoUI

NoUI é um launcher Android minimalista, feito em Java puro, sem Gradle e sem AndroidX.

Ele é uma extensão do ecossistema **JDev**: a mesma ideia de ambiente direto, leve e controlado pelo usuário, levada para o celular.

## O que ele faz

- Relógio fino e semana em círculos sobre o papel de parede.
- Barra de comando curta no rodapé, com prompt `>`.
- Histórico clicável dos últimos comandos e aplicativos abertos.
- Comando `limpar` para apagar histórico e saída.
- Lista de aplicativos só em texto, sem ícones e sem cartões.
- Sem internet e sem permissões desnecessárias.

## Build

O build usa Java puro e as ferramentas do Android SDK diretamente:

```sh
./build.sh
```

A toolchain local fica fora do repositório. O script espera JDK 17, Android platform 34 e build-tools 34 em `./toolchain`.

## Estado

Versão atual: **v1.5**.

Próximo tijolo planejado: trazer JCode, JFiles e JShell para dentro do NoUI.
