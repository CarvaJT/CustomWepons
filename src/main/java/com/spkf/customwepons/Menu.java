package com.spkf.customwepons;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Baú com todas as armas, 45 por página. */
public final class Menu implements InventoryHolder {

    private static final int POR_PAGINA = 45;
    private static final int ANTERIOR = 45;
    private static final int SEGUINTE = 53;

    private final List<Arma> armas;
    private final int pagina;
    private final Inventory inventario;

    private Menu(List<Arma> armas, int pagina) {
        this.armas = armas;
        this.pagina = pagina;
        this.inventario = Bukkit.createInventory(this, 54, Component.text("CustomWepons"));
        int inicio = pagina * POR_PAGINA;
        for (int i = 0; i < POR_PAGINA && inicio + i < armas.size(); i++) {
            inventario.setItem(i, icone(armas.get(inicio + i)));
        }
        ItemStack vidro = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        vidro.editMeta(m -> m.setHideTooltip(true));
        for (int i = POR_PAGINA; i < 54; i++) inventario.setItem(i, vidro);
        if (pagina > 0) inventario.setItem(ANTERIOR, seta("Página anterior"));
        if (inicio + POR_PAGINA < armas.size()) inventario.setItem(SEGUINTE, seta("Página seguinte"));
    }

    public static void abrir(Player jogador, Armas armas) {
        jogador.openInventory(new Menu(List.copyOf(armas.todas()), 0).getInventory());
    }

    public void clicar(Player jogador, int slot) {
        if (slot == ANTERIOR && pagina > 0) {
            jogador.openInventory(new Menu(armas, pagina - 1).getInventory());
        } else if (slot == SEGUINTE && (pagina + 1) * POR_PAGINA < armas.size()) {
            jogador.openInventory(new Menu(armas, pagina + 1).getInventory());
        } else if (slot >= 0 && slot < POR_PAGINA && pagina * POR_PAGINA + slot < armas.size()) {
            CustomWepons.entregar(jogador, armas.get(pagina * POR_PAGINA + slot));
        }
    }

    /** A arma tal e qual, com uma linha a mais a dizer o que o clique faz. */
    private static ItemStack icone(Arma arma) {
        ItemStack item = arma.criar();
        item.editMeta(m -> {
            List<Component> linhas = new ArrayList<>(m.hasLore() ? m.lore() : List.of());
            linhas.add(Component.empty());
            linhas.add(Component.text("Clica para receber", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
            m.lore(linhas);
        });
        return item;
    }

    private static ItemStack seta(String nome) {
        ItemStack item = new ItemStack(Material.ARROW);
        item.editMeta(m -> m.customName(Component.text(nome, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)));
        return item;
    }

    @Override
    public Inventory getInventory() {
        return inventario;
    }
}
