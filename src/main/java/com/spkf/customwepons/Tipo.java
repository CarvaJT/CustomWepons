package com.spkf.customwepons;

import org.bukkit.Material;

import java.util.Locale;

/** Como a arma se comporta em combate. O item em si é sempre o mesmo item neutro ({@link Armas#BASE}). */
public enum Tipo {
    /** Golpe varrido, como as espadas. */
    ESPADA(2031, 2, 1, 0, Material.NETHERITE_SWORD, Material.NETHERITE_INGOT),
    /** Golpe de queda, como a mace. */
    MARTELO(500, 2, 1, 0, Material.MACE, Material.BREEZE_ROD),
    /** Sem golpe varrido; desliga escudos, corta madeira depressa e descasca troncos ({@link Machado}). */
    MACHADO(2031, 1, 2, 5, Material.NETHERITE_AXE, Material.NETHERITE_INGOT),
    /** Só o dano e a velocidade. */
    NORMAL(500, 1, 1, 0, Material.NETHERITE_SWORD, Material.NETHERITE_INGOT);

    final int durabilidade;
    final int gastoPorBloco;
    final int gastoPorGolpe;
    /** Segundos que o escudo de quem se defende fica desligado. 0 = o escudo aguenta. */
    final float quebraEscudo;
    /** Só serve para saber que encantamentos fazem sentido na bigorna. */
    final Material encantaComo;
    final Material reparaCom;

    Tipo(int durabilidade, int gastoPorBloco, int gastoPorGolpe, float quebraEscudo, Material encantaComo, Material reparaCom) {
        this.durabilidade = durabilidade;
        this.gastoPorBloco = gastoPorBloco;
        this.gastoPorGolpe = gastoPorGolpe;
        this.quebraEscudo = quebraEscudo;
        this.encantaComo = encantaComo;
        this.reparaCom = reparaCom;
    }

    static Tipo ler(String texto) {
        try {
            return valueOf(texto.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("tipo desconhecido: '" + texto + "'. Usa espada, martelo, machado ou normal");
        }
    }

    /** Converte o "material:" das versões antigas do arma.yml. */
    static Tipo deMaterialAntigo(String material) {
        String m = material.toUpperCase(Locale.ROOT);
        if (m.endsWith("MACE")) return MARTELO;
        if (m.endsWith("_AXE")) return MACHADO;
        return m.endsWith("_SWORD") ? ESPADA : NORMAL;
    }
}
