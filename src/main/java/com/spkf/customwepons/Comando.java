package com.spkf.customwepons;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class Comando implements TabExecutor {

    private final CustomWepons plugin;

    public Comando(CustomWepons plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender quem, Command comando, String label, String[] args) {
        // Qualquer jogador pode pedir o pack; tudo o resto é só para admins.
        boolean pedePack = !comando.getName().equalsIgnoreCase(CustomWepons.COMANDO_ADMIN) && args.length == 1 && args[0].equalsIgnoreCase("pack");
        if (!pedePack && !quem.hasPermission(CustomWepons.ADMIN)) {
            CustomWepons.dizer(quem, "<gray>Usa <white>/" + label + " pack <gray>para instalar o pack das armas.");
            return true;
        }
        if (args.length == 0 || comando.getName().equalsIgnoreCase(CustomWepons.COMANDO_ADMIN)) {
            if (quem instanceof Player jogador) Menu.abrir(jogador, plugin.armas());
            else ajuda(quem, label);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "dar", "give" -> dar(quem, label, args);
            case "lista", "list" -> CustomWepons.dizer(quem, "<white>Armas: <gray>" + ids().collect(Collectors.joining(", ")));
            case "reload" -> {
                if (plugin.recarregar())
                    CustomWepons.dizer(quem, "<green>Recarregado: " + plugin.armas().todas().size() + " arma(s). <gray>Avisos, se houver, estão na consola.");
                else
                    CustomWepons.dizer(quem, "<red>Falhou, ficou tudo como estava. Vê o erro na consola.");
            }
            case "pack" -> {
                if (!(quem instanceof Player jogador)) CustomWepons.dizer(quem, "<red>Só dentro do jogo.");
                else if (plugin.enviarPack(jogador)) CustomWepons.dizer(quem, "<green>Pack enviado outra vez.");
                else CustomWepons.dizer(quem, "<red>O envio do pack está desligado ou não arrancou. Vê a consola e o config.yml.");
            }
            default -> ajuda(quem, label);
        }
        return true;
    }

    private void dar(CommandSender quem, String label, String[] args) {
        if (args.length != 3) {
            CustomWepons.dizer(quem, "<red>Usa: /" + label + " dar \\<jogador> \\<arma>");
            return;
        }
        Player alvo = Bukkit.getPlayerExact(args[1]);
        Arma arma = plugin.armas().obter(args[2]);
        if (alvo == null) {
            CustomWepons.dizer(quem, "<red>Esse jogador não está online.");
        } else if (arma == null) {
            CustomWepons.dizer(quem, "<red>Essa arma não existe. Vê em /" + label + " lista");
        } else {
            CustomWepons.entregar(alvo, arma);
            CustomWepons.dizer(quem, "<green>" + arma.id() + " entregue a " + alvo.getName() + ".");
        }
    }

    private static void ajuda(CommandSender quem, String label) {
        for (String linha : List.of(" <gray>- menu com todas as armas", " dar \\<jogador> \\<arma>", " lista",
            " reload <gray>- lê outra vez a pasta Wepons", " pack <gray>- volta a enviar-te o resource pack")) {
            CustomWepons.dizer(quem, "<white>/" + label + linha);
        }
    }

    private Stream<String> ids() {
        return plugin.armas().todas().stream().map(Arma::id);
    }

    @Override
    public List<String> onTabComplete(CommandSender quem, Command comando, String label, String[] args) {
        if (comando.getName().equalsIgnoreCase(CustomWepons.COMANDO_ADMIN)) return List.of();
        if (!quem.hasPermission(CustomWepons.ADMIN)) return args.length == 1 ? List.of("pack") : List.of();
        Stream<String> opcoes = switch (args.length) {
            case 1 -> Stream.of("dar", "lista", "reload", "pack");
            case 2 -> args[0].equalsIgnoreCase("dar") ? Bukkit.getOnlinePlayers().stream().map(Player::getName) : Stream.of();
            case 3 -> args[0].equalsIgnoreCase("dar") ? ids() : Stream.of();
            default -> Stream.of();
        };
        String inicio = args[args.length - 1].toLowerCase(Locale.ROOT);
        return opcoes.filter(o -> o.toLowerCase(Locale.ROOT).startsWith(inicio)).toList();
    }
}
