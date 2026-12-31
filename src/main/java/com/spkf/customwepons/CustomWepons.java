package com.spkf.customwepons;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

public final class CustomWepons extends JavaPlugin {

    static final String ADMIN = "customwepons.admin";
    static final String COMANDO_ADMIN = "CustomWeponsAdmin";
    static final Set<String> COMANDOS = Set.of("customweponsadmin", "wepons", "armas", "weapons");
    static final UUID PACK_ID = UUID.fromString("7d0a3b1c-5e0f-4c57-9a51-c0573e905001");
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Armas armas;
    private volatile Pack pack; // lido também pelas threads de rede
    private PackServer servidor;
    private boolean mesmaPorta;
    /** Links já tentados com cada jogador, para não ficar em ciclo. */
    private final Map<UUID, Set<String>> tentativas = new HashMap<>();
    /** Jogadores a quem nenhum caminho funcionou; recebem-no assim que o GitHub estiver pronto. */
    private final Set<UUID> semPack = new HashSet<>();
    private GitHubPack.Estado estadoGitHub = GitHubPack.Estado.POR_VER;
    private BukkitTask vigia;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        armas = new Armas(getDataFolder().toPath(), getFile(), getLogger());
        if (!recarregar()) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        Comando executor = new Comando(this);
        for (String nome : List.of("wepons", COMANDO_ADMIN.toLowerCase(Locale.ROOT))) {
            PluginCommand comando = getCommand(nome);
            comando.setExecutor(executor);
            comando.setTabCompleter(executor);
        }
        // O plugin.yml regista tudo em minúsculas; isto acrescenta o nome com maiúsculas às sugestões do chat.
        getServer().getCommandMap().getKnownCommands().put(COMANDO_ADMIN, getCommand(COMANDO_ADMIN));
        getServer().getPluginManager().registerEvents(new Combate(this), this);
        getServer().getPluginManager().registerEvents(new Machado(this), this);
        getServer().getPluginManager().registerEvents(new Oficina(this), this);
        getServer().getPluginManager().registerEvents(new Escuta(this), this);
    }

    @Override
    public void onDisable() {
        getServer().getCommandMap().getKnownCommands().remove(COMANDO_ADMIN);
        portaDoServer(false);
        pararServidor();
    }

    public Armas armas() {
        return armas;
    }

    /** Lê tudo outra vez. Se algo falhar, mantém o que já estava carregado. */
    public boolean recarregar() {
        try {
            reloadConfig();
            armas.extrair();
            armas.carregar();
            Map<String, Pack.Fonte> fontes = new LinkedHashMap<>();
            for (Arma a : armas.todas()) fontes.put(a.id(), new Pack.Fonte(a.modelo(), a.textura()));
            Pack novo = Pack.criar(fontes);
            Path zip = getDataFolder().toPath().resolve("CustomWeponsPack.zip");
            Files.write(zip, novo.zip());

            boolean mudou = pack == null || !pack.hashHex().equals(novo.hashHex());
            pack = novo;
            arrancarServidor();
            vigiarGitHub();
            if (mudou) getServer().getOnlinePlayers().forEach(this::enviarPack);
            getLogger().info(armas.todas().size() + " arma(s) carregada(s) da pasta " + Armas.PASTA + ".");
            return true;
        } catch (IOException | RuntimeException e) {
            getLogger().log(Level.SEVERE, "Não consegui carregar as armas", e);
            return false;
        }
    }

    private void arrancarServidor() {
        FileConfiguration c = getConfig();
        int porta = c.getInt("resource-pack.porta", 8163);
        boolean preciso = c.getBoolean("resource-pack.enviar", true) && linkExterno().isEmpty();
        portaDoServer(preciso);
        if (servidor != null && preciso && servidor.porta() == porta) {
            servidor.trocar(pack);
            return;
        }
        pararServidor();
        if (!preciso || porta <= 0) return;
        try {
            servidor = new PackServer(porta, pack);
        } catch (IOException | IllegalArgumentException e) {
            getLogger().warning("Não consegui abrir a porta de reserva " + porta + " para o resource pack (" + e.getMessage() + ")."
                + (mesmaPorta ? " Não faz mal, o pack vai pela porta do server." : " Muda resource-pack.porta ou usa resource-pack.url no config.yml."));
        }
    }

    private void portaDoServer(boolean ligar) {
        if (ligar == mesmaPorta) return;
        try {
            if (ligar) PortaDoServer.ligar(() -> pack);
            else PortaDoServer.desligar();
            mesmaPorta = ligar;
        } catch (LinkageError e) {
            mesmaPorta = false;
            getLogger().warning("Este Paper não deixa enviar o pack pela porta do server (" + e + "). Fica só a porta de reserva.");
        }
    }

    private void pararServidor() {
        if (servidor != null) servidor.close();
        servidor = null;
    }

    private String linkExterno() {
        return getConfig().getString("resource-pack.url", "").trim();
    }

    /** Pede ao jogador para instalar o pack. @return false se não há forma de o enviar */
    public boolean enviarPack(Player jogador) {
        tentativas.remove(jogador.getUniqueId());
        return enviarProximo(jogador);
    }

    /** Um caminho para o zip. Sem hash, o cliente aceita o ficheiro que lá estiver. */
    record Link(String url, byte[] hash) {}

    /** Envia pelo próximo caminho ainda não tentado com este jogador. */
    private boolean enviarProximo(Player jogador) {
        FileConfiguration c = getConfig();
        if (!c.getBoolean("resource-pack.enviar", true)) return false;
        List<Link> links = links(jogador);
        Set<String> usados = tentativas.computeIfAbsent(jogador.getUniqueId(), id -> new HashSet<>());
        for (Link link : links) {
            if (!usados.add(link.url())) continue;
            String pergunta = c.getString("resource-pack.mensagem", "Queres instalar o pack das armas custom?");
            jogador.addResourcePack(PACK_ID, link.url(), link.hash(), pergunta, c.getBoolean("resource-pack.obrigatorio", false));
            return true;
        }
        return false;
    }

    private List<Link> links(Player jogador) {
        String externo = linkExterno();
        if (!externo.isEmpty()) return List.of(new Link(externo, null));
        InetSocketAddress virtual = jogador.getVirtualHost();
        String host = getConfig().getString("resource-pack.endereco", "").trim();
        if (host.isEmpty() && virtual != null) host = limparEndereco(virtual.getHostString());
        List<String> locais = montarLinks(host, mesmaPorta ? (virtual != null ? virtual.getPort() : getServer().getPort()) : 0,
            servidor == null ? 0 : servidor.porta(), pack.hashHex());
        return ordenar(linkGitHub(), estadoGitHub, locais, pack.sha1());
    }

    /** O GitHub vai à frente se tiver o zip certo; se tiver outro, fica para último recurso. */
    static List<Link> ordenar(String github, GitHubPack.Estado estado, List<String> locais, byte[] sha1) {
        List<Link> links = new ArrayList<>();
        for (String local : locais) links.add(new Link(local, sha1));
        if (github.isEmpty()) return links;
        switch (estado) {
            case IGUAL -> links.add(0, new Link(github, sha1));
            case DIFERENTE, POR_VER -> links.add(new Link(github, null));
            case FECHADO, SEM_RESPOSTA -> { }
        }
        return links;
    }

    private String linkGitHub() {
        // Quem já tinha o config.yml sem esta linha fica com o valor de origem.
        String github = getConfig().getString("resource-pack.github");
        return github == null ? "" : github.trim();
    }

    /** Confirma o zip do GitHub agora e, enquanto não estiver certo, outra vez de 5 em 5 minutos. */
    private void vigiarGitHub() {
        if (vigia != null) vigia.cancel();
        vigia = null;
        estadoGitHub = GitHubPack.Estado.POR_VER;
        String url = linkGitHub();
        if (url.isEmpty() || !linkExterno().isEmpty() || !getConfig().getBoolean("resource-pack.enviar", true)) return;
        Pack aVer = pack;
        vigia = getServer().getScheduler().runTaskTimerAsynchronously(this, () -> {
            GitHubPack.Estado estado = GitHubPack.verificar(url, aVer.sha1());
            if (isEnabled()) getServer().getScheduler().runTask(this, () -> gitHubVisto(aVer, estado));
        }, 1, 5 * 60 * 20);
    }

    void gitHubVisto(Pack visto, GitHubPack.Estado estado) {
        if (visto != pack || estado == estadoGitHub) return;
        estadoGitHub = estado;
        if (estado != GitHubPack.Estado.IGUAL) {
            getLogger().warning("Pack no GitHub: " + estado.explicacao + ". Volto a ver daqui a 5 minutos.");
            return;
        }
        if (vigia != null) vigia.cancel();
        vigia = null;
        getLogger().info("Pack no GitHub confirmado. Os jogadores descarregam-no de lá.");
        for (UUID id : List.copyOf(semPack)) {
            semPack.remove(id);
            Player jogador = getServer().getPlayer(id);
            if (jogador != null) enviarPack(jogador);
        }
    }

    /** Primeiro a porta do server, depois a de reserva. Porta 0 = caminho desligado. */
    static List<String> montarLinks(String host, int portaServer, int portaReserva, String hash) {
        List<String> links = new ArrayList<>();
        if (host == null || host.isEmpty()) return links;
        if (portaServer > 0) links.add("http://" + host + ":" + portaServer + PortaDoServer.CAMINHO + hash + ".zip");
        if (portaReserva > 0) links.add("http://" + host + ":" + portaReserva + "/" + hash + ".zip");
        return links;
    }

    void esquecer(Player jogador) {
        semPack.remove(jogador.getUniqueId());
        tentativas.remove(jogador.getUniqueId());
    }

    /** Recusou: explica o que perde e deixa um botão no chat para mudar de ideias. */
    void packRecusado(Player jogador) {
        dizer(jogador, "<gray>Sem o pack, as armas custom aparecem como um cubo roxo. "
            + "<click:run_command:'/wepons pack'><hover:show_text:'Instalar o pack'><green><bold>[INSTALAR PACK]</bold></green></hover></click>");
        dizer(jogador, "<dark_gray>Se nada aparecer: lista de servers, Editar, e põe os pacotes de recursos do server em \"Perguntar\".");
    }

    /** O endereço vem do cliente, por isso só passa se parecer mesmo um domínio ou IP. */
    static String limparEndereco(String host) {
        int lixo = host.indexOf('\0'); // alguns clientes com mods colam dados a seguir a um \0
        if (lixo >= 0) host = host.substring(0, lixo);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (host.matches("[A-Za-z0-9.-]+")) return host;
        if (host.matches("[0-9A-Fa-f:.]+")) return "[" + host + "]";
        return null;
    }

    void packFalhou(Player jogador, String motivo) {
        if (enviarProximo(jogador)) return;
        semPack.add(jogador.getUniqueId());
        String porque = estadoGitHub.explicacao.isEmpty() ? "" : " No GitHub: " + estadoGitHub.explicacao + ".";
        getLogger().warning(jogador.getName() + " não conseguiu receber o resource pack (" + motivo + ")." + porque);
        if (jogador.hasPermission(ADMIN))
            dizer(jogador, "<red>O resource pack não chegou (" + motivo + ").</red><gray>" + porque);
    }

    static void entregar(Player jogador, Arma arma) {
        for (ItemStack resto : jogador.getInventory().addItem(arma.criar()).values()) {
            jogador.getWorld().dropItem(jogador.getLocation(), resto);
        }
    }

    static void dizer(Audience quem, String mensagem) {
        quem.sendMessage(MM.deserialize("<dark_gray>[<white>CustomWepons</white>]</dark_gray> " + mensagem));
    }
}
