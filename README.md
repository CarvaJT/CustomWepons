# CustomWepons

Plugin de armas custom em 3D para Paper 26.2 e 26.3.

![Armas](preview.png)

| Ficheiro | Para que serve |
| --- | --- |
| `CustomWepons.jar` | O plugin. Vai para a pasta `plugins` do server. |
| `CustomWeponsPack.zip` | O resource pack que os jogadores descarregam ao entrar. |
| `src/` | O código e as armas, uma pasta por arma em `src/main/resources/Wepons`. |

## Importante

- Este repositório tem de estar **público**. Privado, os jogadores recebem erro 404 ao descarregar o pack.
- Não mudes o nome nem o sítio do `CustomWeponsPack.zip`, porque o plugin vai buscá-lo a esse link.
- Se mudares armas no server, substitui aqui o zip pelo que está em `plugins/CustomWepons/CustomWeponsPack.zip`.

## Comandos

| Comando | Quem | O que faz |
| --- | --- | --- |
| `/CustomWeponsAdmin` | ops | Baú com todas as armas |
| `/wepons dar <jogador> <arma>` | ops | Dá uma arma |
| `/wepons reload` | ops | Lê outra vez a pasta `Wepons` |
| `/wepons pack` | todos | Volta a pedir o resource pack |
