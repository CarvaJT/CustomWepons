package com.spkf.customwepons;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Repairable;
import io.papermc.paper.datacomponent.item.Tool;
import io.papermc.paper.datacomponent.item.Weapon;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.keys.tags.BlockTypeTagKeys;
import io.papermc.paper.registry.set.RegistrySet;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.util.TriState;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.BlockType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Le a pasta Wepons: cada subpasta (arma.yml + modelo.json + textura.png) e uma arma. */
public final class Armas {

    static final String PASTA = "Wepons";
    /**
     * O Minecraft sem mods não aceita ids novos, por isso cada arma assenta num item que não faz nada no jogo.
     * O nome, o aspeto, o dano e a durabilidade são todos da arma.
     */
    static final Material BASE = Material.ANGLER_POTTERY_SHERD;
    private static final NamespacedKey CHAVE = new NamespacedKey(Pack.NAMESPACE, "arma");
    private static final Pattern MATERIAL_ANTIGO =
        Pattern.compile("(?m)(?:^# Item do Minecraft por baixo.*\\R)?^material:[ \\t]*[\"']?([\\w:]+)[\"']?.*$");
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final Path pasta;
    private final File jar;
    private final Logger log;
    private Map<String, Arma> armas = Map.of();

    public Armas(Path dados, File jar, Logger log) {
        this.pasta = dados.resolve(PASTA);
        this.jar = jar;
        this.log = log;
    }

    public Collection<Arma> todas() {
        return armas.values();
    }

    public Arma obter(String id) {
        return armas.get(id.toLowerCase(Locale.ROOT));
    }

    /**
     * Copia as armas que vem no jar. O arma.yml nunca e pisado; o modelo e a textura sao
     * atualizados com o plugin, a não ser que a arma tenha "aparencia-propria: true".
     */
    public void extrair() throws IOException {
        Files.createDirectories(pasta);
        try (JarFile ficheiro = new JarFile(jar)) {
            for (JarEntry entrada : Collections.list(ficheiro.entries())) {
                String nome = entrada.getName();
                if (entrada.isDirectory() || !nome.startsWith(PASTA + "/")) continue;
                Path destino = pasta.resolve(nome.substring(PASTA.length() + 1)).normalize();
                if (!destino.startsWith(pasta)) continue;
                if (Files.exists(destino) && (nome.endsWith(".yml") || aparenciaPropria(destino.getParent()))) continue;
                Files.createDirectories(destino.getParent());
                try (InputStream in = ficheiro.getInputStream(entrada)) {
                    Files.copy(in, destino, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private boolean aparenciaPropria(Path pastaArma) {
        File yml = pastaArma.resolve("arma.yml").toFile();
        if (!yml.isFile()) return false;
        try {
            return ler(yml).getBoolean("aparencia-propria", false);
        } catch (IOException | InvalidConfigurationException e) {
            return true; // na duvida não pisa ficheiros do dono
        }
    }

    public void carregar() throws IOException {
        Map<String, Arma> novas = new TreeMap<>();
        List<Path> pastas;
        try (Stream<Path> s = Files.list(pasta)) {
            pastas = s.filter(Files::isDirectory).sorted().toList();
        }
        for (Path p : pastas) {
            String id = p.getFileName().toString();
            try {
                Arma arma = carregarUma(id, p);
                if (arma != null) novas.put(id, arma);
            } catch (IOException | InvalidConfigurationException | IllegalArgumentException e) {
                log.warning("Arma '" + id + "' ignorada: " + e.getMessage());
            }
        }
        armas = Collections.unmodifiableMap(novas);
    }

    private static YamlConfiguration ler(File f) throws IOException, InvalidConfigurationException {
        YamlConfiguration yml = new YamlConfiguration();
        yml.load(f);
        return yml;
    }

    private Arma carregarUma(String id, Path p) throws IOException, InvalidConfigurationException {
        if (!id.matches("[a-z0-9_]+"))
            throw new IllegalArgumentException("o nome da pasta só pode ter letras minúsculas, números e _");
        Path modelo = exigir(p, "modelo.json");
        Path textura = exigir(p, "textura.png");
        Path ficheiro = exigir(p, "arma.yml");
        String texto = Files.readString(ficheiro);
        String migrado = migrar(texto);
        // Mudou de nome na 1.7.1. Só mexe se ainda lá estiver o nome de origem.
        if (id.equals("foice_dos_deuses")) migrado = migrado.replace("<bold>Foice dos Deuses</bold>", "<bold>Foice Galática</bold>");
        if (!migrado.equals(texto)) Files.writeString(ficheiro, migrado);
        YamlConfiguration yml = ler(ficheiro.toFile());
        if (!yml.getBoolean("ativa", true)) return null;

        Tipo tipo = Tipo.ler(yml.getString("tipo", ""));
        int durabilidade = yml.getInt("durabilidade", tipo.durabilidade);
        if (durabilidade < 1) throw new IllegalArgumentException("a durabilidade tem de ser 1 ou mais");
        boolean inquebravel = yml.getBoolean("inquebravel", false);

        ItemStack item = new ItemStack(BASE);
        ItemMeta meta = item.getItemMeta();
        meta.itemName(texto(yml.getString("nome", id)));
        meta.lore(yml.getStringList("descricao").stream().map(Armas::texto).toList());
        meta.setItemModel(new NamespacedKey(Pack.NAMESPACE, id));
        meta.setUnbreakable(inquebravel);
        if (yml.getBoolean("brilho", false)) meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(CHAVE, PersistentDataType.STRING, id);

        // Definir um atributo apaga os de origem do item, por isso sao precisos os dois ou nenhum.
        if (yml.contains("dano") != yml.contains("velocidade"))
            throw new IllegalArgumentException("mete 'dano' e 'velocidade' juntos, ou tira os dois");
        if (yml.contains("dano")) {
            atributo(meta, Attribute.ATTACK_DAMAGE, "base_attack_damage", yml.getDouble("dano") - 1.0);
            atributo(meta, Attribute.ATTACK_SPEED, "base_attack_speed", yml.getDouble("velocidade") - 4.0);
        }

        ConfigurationSection encantamentos = yml.getConfigurationSection("encantamentos");
        if (encantamentos != null) {
            for (String nome : encantamentos.getKeys(false)) {
                NamespacedKey chave = NamespacedKey.fromString(nome.toLowerCase(Locale.ROOT));
                Enchantment enc = chave == null ? null
                    : RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(chave);
                int nivel = encantamentos.getInt(nome);
                if (enc == null || nivel < 1 || nivel > 255) {
                    log.warning("Arma '" + id + "': encantamento inválido '" + nome + ": " + encantamentos.get(nome) + "'");
                    continue;
                }
                meta.addEnchant(enc, nivel, true);
            }
        }
        item.setItemMeta(meta);
        tornarArma(item, tipo, inquebravel ? 0 : durabilidade);
        return new Arma(id, tipo, item, modelo, textura);
    }

    /** Dá ao item neutro o que faz dele uma arma: não empilha, gasta-se, repara-se. */
    private static void tornarArma(ItemStack item, Tipo tipo, int durabilidade) {
        item.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        item.setData(DataComponentTypes.WEAPON, Weapon.weapon()
            .itemDamagePerAttack(tipo.gastoPorGolpe).disableBlockingForSeconds(tipo.quebraEscudo));
        Tool.Builder ferramenta = Tool.tool().damagePerBlock(tipo.gastoPorBloco).canDestroyBlocksInCreative(false);
        if (tipo == Tipo.MACHADO) {
            Registry<BlockType> blocos = RegistryAccess.registryAccess().getRegistry(RegistryKey.BLOCK);
            if (blocos.hasTag(BlockTypeTagKeys.MINEABLE_AXE)) // 9 = velocidade da netherite
                ferramenta.addRule(Tool.rule(blocos.getTag(BlockTypeTagKeys.MINEABLE_AXE), 9f, TriState.TRUE));
        }
        item.setData(DataComponentTypes.TOOL, ferramenta);
        if (durabilidade == 0) return;
        item.setData(DataComponentTypes.MAX_DAMAGE, durabilidade);
        item.setData(DataComponentTypes.DAMAGE, 0);
        TypedKey<ItemType> reparo = TypedKey.create(RegistryKey.ITEM, tipo.reparaCom.getKey());
        item.setData(DataComponentTypes.REPAIRABLE, Repairable.repairable(RegistrySet.keySet(RegistryKey.ITEM, List.of(reparo))));
    }

    /** @return o id da arma, ou null se o item não for uma arma deste plugin */
    static String idDe(ItemStack item) {
        if (item == null || item.getType() != BASE) return null;
        return item.getPersistentDataContainer().get(CHAVE, PersistentDataType.STRING);
    }

    /** @return a arma a que este item pertence, ou null */
    public Arma de(ItemStack item) {
        String id = idDe(item);
        return id == null ? null : armas.get(id);
    }

    /** Passa os arma.yml da 1.1 ("material: X") para "tipo:", sem mexer em mais nada do ficheiro. */
    static String migrar(String yml) {
        if (Pattern.compile("(?m)^tipo:").matcher(yml).find()) return yml;
        Matcher m = MATERIAL_ANTIGO.matcher(yml);
        if (!m.find()) return yml;
        String novo = "# Como luta: espada (golpe varrido), martelo (golpe de queda), machado (parte escudos) ou normal.\ntipo: "
            + Tipo.deMaterialAntigo(m.group(1)).name().toLowerCase(Locale.ROOT);
        return yml.substring(0, m.start()) + novo + yml.substring(m.end());
    }

    /** Usa os mesmos ids do jogo base, para o tooltip mostrar o total a verde como nas armas normais. */
    private static void atributo(ItemMeta meta, Attribute tipo, String chave, double valor) {
        meta.addAttributeModifier(tipo, new AttributeModifier(NamespacedKey.minecraft(chave), valor,
            AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
    }

    private static Path exigir(Path pasta, String nome) {
        Path p = pasta.resolve(nome);
        if (!Files.isRegularFile(p)) throw new IllegalArgumentException("falta o ficheiro " + nome);
        return p;
    }

    private static Component texto(String s) {
        return MM.deserialize(s).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}
