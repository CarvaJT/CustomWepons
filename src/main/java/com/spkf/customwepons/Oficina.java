package com.spkf.customwepons;

import com.destroystokyo.paper.event.inventory.PrepareGrindstoneEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.block.Container;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;

import java.util.Map;
import java.util.Objects;

/** Impede que as armas sejam gastas como o item neutro que têm por baixo e deixa encantá-las na bigorna. */
public final class Oficina implements Listener {

    private final CustomWepons plugin;

    public Oficina(CustomWepons plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void mesa(PrepareItemCraftEvent e) {
        if (temArma(e.getInventory().getMatrix())) e.getInventory().setResult(null);
    }

    @EventHandler(ignoreCancelled = true)
    public void crafter(CrafterCraftEvent e) {
        if (e.getBlock().getState(false) instanceof Container c && temArma(c.getInventory().getContents())) e.setCancelled(true);
    }

    @EventHandler
    public void mo(PrepareGrindstoneEvent e) {
        if (misturaErrada(e.getInventory().getUpperItem(), e.getInventory().getLowerItem())) e.setResult(null);
    }

    @EventHandler
    public void bigorna(PrepareAnvilEvent e) {
        ItemStack primeiro = e.getInventory().getFirstItem();
        ItemStack segundo = e.getInventory().getSecondItem();
        if (misturaErrada(primeiro, segundo)) {
            e.setResult(null);
            return;
        }
        Arma arma = plugin.armas().de(primeiro);
        if (arma == null || segundo == null || !(segundo.getItemMeta() instanceof EnchantmentStorageMeta livro)) return;

        ItemStack feito = primeiro.clone();
        ItemMeta meta = feito.getItemMeta();
        int custo = encantar(meta, livro.getStoredEnchants(), new ItemStack(arma.tipo().encantaComo));
        if (custo == 0) {
            e.setResult(null);
            return;
        }
        int trabalho = trabalhoAnterior(meta);
        int trabalhoLivro = trabalhoAnterior(livro);
        custo += trabalho + trabalhoLivro;
        String nome = e.getView().getRenameText();
        if (nome != null && !nome.isBlank()) {
            Component antigo = meta.customName();
            if (antigo == null || !PlainTextComponentSerializer.plainText().serialize(antigo).equals(nome)) {
                meta.customName(Component.text(nome));
                custo++;
            }
        }
        if (custo >= e.getView().getMaximumRepairCost()) {
            e.getView().setRepairCost(custo); // o cliente mostra "demasiado caro"
            e.setResult(null);
            return;
        }
        if (meta instanceof Repairable r) r.setRepairCost(Math.max(trabalho, trabalhoLivro) * 2 + 1);
        feito.setItemMeta(meta);
        e.setResult(feito);
        e.getView().setRepairCost(custo);
    }

    /** Junta os encantamentos do livro que servem para a arma. @return custo em níveis, 0 se nenhum serve */
    static int encantar(ItemMeta meta, Map<Enchantment, Integer> livro, ItemStack referencia) {
        int custo = 0;
        for (Map.Entry<Enchantment, Integer> entrada : livro.entrySet()) {
            Enchantment enc = entrada.getKey();
            if (!enc.canEnchantItem(referencia)) continue;
            if (meta.getEnchants().keySet().stream().anyMatch(o -> !o.equals(enc) && enc.conflictsWith(o))) continue;
            int atual = meta.getEnchantLevel(enc);
            int novo = nivelFinal(atual, entrada.getValue(), enc.getMaxLevel());
            if (novo <= atual) continue;
            meta.addEnchant(enc, novo, true);
            custo += Math.max(1, enc.getAnvilCost() / 2) * novo;
        }
        return custo;
    }

    static int nivelFinal(int atual, int doLivro, int maximo) {
        int novo = atual == doLivro ? atual + 1 : Math.max(atual, doLivro);
        return Math.max(atual, Math.min(novo, maximo));
    }

    private static int trabalhoAnterior(ItemMeta meta) {
        return meta instanceof Repairable r && r.hasRepairCost() ? r.getRepairCost() : 0;
    }

    /** Duas armas diferentes, ou uma arma com o item neutro normal: para o jogo base são o mesmo item. */
    private boolean misturaErrada(ItemStack a, ItemStack b) {
        if (a == null || b == null || a.getType() != Armas.BASE || b.getType() != Armas.BASE) return false;
        return !Objects.equals(Armas.idDe(a), Armas.idDe(b));
    }

    private static boolean temArma(ItemStack[] itens) {
        for (ItemStack item : itens) {
            if (Armas.idDe(item) != null) return true;
        }
        return false;
    }
}
