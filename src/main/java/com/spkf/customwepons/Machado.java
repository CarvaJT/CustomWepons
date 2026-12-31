package com.spkf.customwepons;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Orientable;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Descascar troncos com o botão direito. Partir escudos e cortar madeira vêm dos componentes postos em {@link Armas}. */
public final class Machado implements Listener {

    private final CustomWepons plugin;
    /** Tick em que cada jogador descascou, para a outra mão não pôr um bloco com o mesmo clique. */
    private final Map<UUID, Integer> descascou = new HashMap<>();

    public Machado(CustomWepons plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void sair(PlayerQuitEvent e) {
        descascou.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void clicar(PlayerInteractEvent e) {
        Block bloco = e.getClickedBlock();
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || bloco == null) return;
        Player jogador = e.getPlayer();
        if (e.getHand() == EquipmentSlot.OFF_HAND) {
            Integer tick = descascou.get(jogador.getUniqueId());
            if (tick != null && Bukkit.getCurrentTick() - tick <= 1) e.setCancelled(true);
            return;
        }
        // Outro plugin (proteções, por exemplo) já disse que não.
        if (e.useInteractedBlock() == Event.Result.DENY || e.useItemInHand() == Event.Result.DENY) return;
        if (jogador.getGameMode() == GameMode.ADVENTURE || jogador.getGameMode() == GameMode.SPECTATOR) return;
        Arma arma = plugin.armas().de(jogador.getInventory().getItemInMainHand());
        if (arma == null || arma.tipo() != Tipo.MACHADO) return;
        // Como no jogo: com um escudo na outra mão, o clique é para o escudo, a não ser agachado.
        if (jogador.getInventory().getItemInOffHand().getType() == Material.SHIELD && !jogador.isSneaking()) return;
        Material novo = descascado(bloco.getType());
        if (novo == null) return;

        BlockData dados = novo.createBlockData();
        if (dados instanceof Orientable depois && bloco.getBlockData() instanceof Orientable antes) depois.setAxis(antes.getAxis());
        if (!new EntityChangeBlockEvent(jogador, bloco, dados).callEvent()) return;
        bloco.setBlockData(dados);
        descascou.put(jogador.getUniqueId(), Bukkit.getCurrentTick());
        bloco.getWorld().playSound(bloco.getLocation().add(0.5, 0.5, 0.5), Sound.ITEM_AXE_STRIP, SoundCategory.BLOCKS, 1, 1);
        jogador.swingMainHand();
        jogador.damageItemStack(EquipmentSlot.HAND, 1);
    }

    /** OAK_LOG dá STRIPPED_OAK_LOG, e assim para todas as madeiras. @return null se o bloco não se descasca */
    static Material descascado(Material bloco) {
        return Material.getMaterial("STRIPPED_" + bloco.name());
    }
}
