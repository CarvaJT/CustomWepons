package com.spkf.customwepons;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Bukkit;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * As armas não são espadas nem maces do jogo, por isso o golpe varrido e o golpe de queda são feitos aqui,
 * com as contas do jogo base.
 */
public final class Combate implements Listener {

    private final CustomWepons plugin;
    /** Carga do ataque, guardada antes de o jogo a pôr a zero. */
    private final Map<UUID, Float> carga = new HashMap<>();
    /** Tick do último golpe de queda, para o próprio jogador não levar o dano de cair. */
    private final Map<UUID, Integer> ultimoSmash = new HashMap<>();
    private boolean aVarrer;

    public Combate(CustomWepons plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void antesDoAtaque(PrePlayerAttackEntityEvent e) {
        carga.put(e.getPlayer().getUniqueId(), e.getPlayer().getAttackCooldown());
    }

    @EventHandler
    public void sair(PlayerQuitEvent e) {
        carga.remove(e.getPlayer().getUniqueId());
        ultimoSmash.remove(e.getPlayer().getUniqueId());
    }

    /** Soma o dano da queda antes dos outros plugins verem o valor final. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void danoDaQueda(EntityDamageByEntityEvent e) {
        Player jogador = atacante(e, Tipo.MARTELO);
        if (jogador == null || !emQueda(jogador)) return;
        int densidade = jogador.getInventory().getItemInMainHand().getEnchantmentLevel(Enchantment.DENSITY);
        double bonus = bonusQueda(jogador.getFallDistance(), densidade);
        e.setDamage(e.getDamage() + (e.isCritical() ? bonus * 1.5 : bonus));
    }

    /** Só depois de o golpe estar confirmado: ninguém o cancelou. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void golpe(EntityDamageByEntityEvent e) {
        Player martelo = atacante(e, Tipo.MARTELO);
        if (martelo != null && emQueda(martelo)) {
            smash(martelo, e.getEntity());
            return;
        }
        Player espada = atacante(e, Tipo.ESPADA);
        if (espada != null && e.getEntity() instanceof LivingEntity alvo) {
            float forca = carga.getOrDefault(espada.getUniqueId(), 0f);
            boolean noChao = ((Entity) espada).isOnGround();
            if (forca > 0.9f && noChao && !e.isCritical() && !espada.isSprinting()) varrer(espada, alvo, e.getDamage());
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void cair(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        Integer tick = ultimoSmash.get(e.getEntity().getUniqueId());
        if (tick != null && Bukkit.getCurrentTick() - tick <= 2) e.setCancelled(true);
    }

    private Player atacante(EntityDamageByEntityEvent e, Tipo tipo) {
        if (aVarrer || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return null;
        if (!(e.getDamager() instanceof Player jogador)) return null;
        Arma arma = plugin.armas().de(jogador.getInventory().getItemInMainHand());
        return arma != null && arma.tipo() == tipo ? jogador : null;
    }

    private static boolean emQueda(Player jogador) {
        return jogador.getFallDistance() > 1.5f && !jogador.isGliding();
    }

    /** 4 por bloco até 3 blocos, 2 por bloco até 8, 1 por bloco daí para cima; Density soma 0.5 por nível e bloco. */
    static double bonusQueda(double queda, int densidade) {
        double base = queda <= 3 ? 4 * queda : queda <= 8 ? 12 + 2 * (queda - 3) : 22 + (queda - 8);
        return base + 0.5 * densidade * queda;
    }

    private void smash(Player jogador, Entity alvo) {
        float queda = jogador.getFallDistance();
        ultimoSmash.put(jogador.getUniqueId(), Bukkit.getCurrentTick());
        jogador.setVelocity(jogador.getVelocity().setY(0.01));
        // No tick a seguir, para o Wind Burst ainda ver a queda neste.
        plugin.getServer().getScheduler().runTask(plugin, () -> jogador.setFallDistance(0));

        Location onde = alvo.getLocation();
        Sound som = !alvo.isOnGround() ? Sound.ITEM_MACE_SMASH_AIR
            : queda > 5 ? Sound.ITEM_MACE_SMASH_GROUND_HEAVY : Sound.ITEM_MACE_SMASH_GROUND;
        jogador.getWorld().playSound(jogador.getLocation(), som, SoundCategory.PLAYERS, 1, 1);
        if (alvo.isOnGround()) jogador.getWorld().playEffect(onde, Effect.SMASH_ATTACK, 750);

        for (Entity perto : alvo.getNearbyEntities(3.5, 3.5, 3.5)) {
            if (!(perto instanceof LivingEntity vivo) || !podeAtingir(jogador, vivo)) continue;
            Vector dir = vivo.getLocation().toVector().subtract(onde.toVector());
            double distancia = dir.length();
            double forca = (3.5 - distancia) * 0.7 * (queda > 5 ? 2 : 1) * (1 - valor(vivo, Attribute.KNOCKBACK_RESISTANCE));
            if (distancia < 1.0E-4 || forca <= 0) continue;
            dir.multiply(forca / distancia);
            vivo.setVelocity(vivo.getVelocity().add(new Vector(dir.getX(), 0.7, dir.getZ())));
        }
    }

    private void varrer(Player jogador, LivingEntity alvo, double dano) {
        double danoVarrido = 1 + valor(jogador, Attribute.SWEEPING_DAMAGE_RATIO) * dano;
        double yaw = Math.toRadians(jogador.getLocation().getYaw());
        double sen = Math.sin(yaw);
        double cos = Math.cos(yaw);
        DamageSource fonte = DamageSource.builder(DamageType.PLAYER_ATTACK)
            .withCausingEntity(jogador).withDirectEntity(jogador).build();
        aVarrer = true; // o dano a seguir volta a passar por estes eventos
        try {
            for (Entity perto : alvo.getNearbyEntities(1, 0.25, 1)) {
                if (!(perto instanceof LivingEntity vivo) || !podeAtingir(jogador, vivo)) continue;
                if (vivo.getLocation().distanceSquared(jogador.getLocation()) >= 9) continue;
                double antes = vivo.getHealth();
                vivo.damage(danoVarrido, fonte);
                if (vivo.getHealth() < antes) vivo.knockback(0.4, sen, -cos);
            }
        } finally {
            aVarrer = false;
        }
        jogador.getWorld().playSound(jogador.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 1, 1);
        jogador.getWorld().spawnParticle(Particle.SWEEP_ATTACK, jogador.getLocation().add(-sen, jogador.getHeight() / 2, cos), 1, 0, 0, 0, 0);
    }

    private static boolean podeAtingir(Player jogador, LivingEntity outro) {
        if (outro.equals(jogador) || outro.isInvulnerable()) return false;
        if (outro instanceof ArmorStand suporte && suporte.isMarker()) return false;
        if (outro instanceof Tameable animal && jogador.getUniqueId().equals(animal.getOwnerUniqueId())) return false;
        return !(outro instanceof Player vitima) || jogador.canSee(vitima) && podeLutar(jogador, vitima);
    }

    private static boolean podeLutar(Player jogador, Player vitima) {
        return switch (vitima.getGameMode()) {
            case CREATIVE, SPECTATOR -> false;
            default -> {
                var equipa = jogador.getScoreboard().getEntityTeam(jogador);
                yield equipa == null || equipa.allowFriendlyFire() || !equipa.hasEntity(vitima);
            }
        };
    }

    private static double valor(LivingEntity quem, Attribute atributo) {
        AttributeInstance a = quem.getAttribute(atributo);
        return a == null ? 0 : a.getValue();
    }
}
