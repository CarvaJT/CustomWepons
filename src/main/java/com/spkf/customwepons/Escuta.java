package com.spkf.customwepons;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import java.util.Locale;

public final class Escuta implements Listener {

    private final CustomWepons plugin;

    public Escuta(CustomWepons plugin) {
        this.plugin = plugin;
    }

    /** O Paper distingue maiúsculas nos comandos; assim /customWEPONSadmin também funciona. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void comando(PlayerCommandPreprocessEvent e) {
        String[] partes = e.getMessage().split(" ", 2);
        String nome = partes[0].substring(1).toLowerCase(Locale.ROOT);
        if (!CustomWepons.COMANDOS.contains(nome)) return;
        e.setMessage("/" + nome + (partes.length > 1 ? " " + partes[1] : ""));
    }

    @EventHandler
    public void entrar(PlayerJoinEvent e) {
        plugin.enviarPack(e.getPlayer());
    }

    @EventHandler
    public void sair(PlayerQuitEvent e) {
        plugin.esquecer(e.getPlayer());
    }

    @EventHandler
    public void estadoPack(PlayerResourcePackStatusEvent e) {
        if (!e.getID().equals(CustomWepons.PACK_ID)) return;
        switch (e.getStatus()) {
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> plugin.packFalhou(e.getPlayer(), e.getStatus().name());
            case DECLINED -> plugin.packRecusado(e.getPlayer());
            case SUCCESSFULLY_LOADED -> plugin.esquecer(e.getPlayer());
            default -> { }
        }
    }

    @EventHandler
    public void clicar(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!(e.getWhoClicked() instanceof Player jogador) || !jogador.hasPermission(CustomWepons.ADMIN)) return;
        int slot = e.getSlot();
        // Mexer em inventarios dentro do proprio clique da problemas; faz-se no tick a seguir.
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (jogador.isOnline()) menu.clicar(jogador, slot);
        });
    }

    @EventHandler
    public void arrastar(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Menu) e.setCancelled(true);
    }
}
