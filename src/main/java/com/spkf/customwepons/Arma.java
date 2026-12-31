package com.spkf.customwepons;

import org.bukkit.inventory.ItemStack;

import java.nio.file.Path;

/** Uma arma carregada de Wepons/&lt;id&gt;/. */
public record Arma(String id, Tipo tipo, ItemStack item, Path modelo, Path textura) {

    /** Cópia nova do item, pronta a entregar. */
    public ItemStack criar() {
        return item.clone();
    }
}
