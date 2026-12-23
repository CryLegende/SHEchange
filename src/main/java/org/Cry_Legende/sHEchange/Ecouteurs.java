package org.Cry_Legende.sHEchange;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Évènements autour des échanges. Les clics et la fermeture du menu arrivent sur le fil principal ; dégâts, morts,
 * téléportations et changements de monde peuvent venir d'un fil de monde : ils ne font qu'annuler l'échange, qui rend
 * les objets sur le bon fil.
 */
final class Ecouteurs implements Listener {

    private final SHEchange plugin;
    /** Dernier clic joué par l'échange (fil principal) : un clic annulé qui n'est pas lui a été pris par un autre plugin. */
    private InventoryClickEvent joue;

    Ecouteurs(SHEchange plugin) {
        this.plugin = plugin;
    }

    private static Menu menu(org.bukkit.inventory.InventoryView vue) {
        return vue.getTopInventory().getHolder(false) instanceof Menu m ? m : null;
    }

    // dernier à décider (HIGHEST) : un clic annulé ici ne peut plus être rétabli par un autre plugin ; un clic déjà
    // annulé par un autre plugin n'est pas joué
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void clic(InventoryClickEvent e) {
        Menu m = menu(e.getView());
        if (m == null || !(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        joue = e;
        Echange.Cote c = m.echange.coteDe(p.getUniqueId());
        // un clic n'agit que sur le côté de celui qui clique : le menu d'un autre (vu par un autre plugin) est refusé
        if (!plugin.principal() || c == null || c.indice != m.cote) {
            e.setCancelled(true);
            return;
        }
        m.echange.clic(p, m.echange.cote(m.cote), e);
    }

    /** Un clic du joueur dans son inventaire, déjà pris par un autre plugin (qui l'a annulé). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void clicTiers(InventoryClickEvent e) {
        if (!e.isCancelled() || e == joue || !plugin.principal() || e.getRawSlot() < Reglages.TAILLE_MENU) {
            return;
        }
        Menu m = menu(e.getView());
        if (m == null || !(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        Echange.Cote c = m.echange.coteDe(p.getUniqueId());
        if (c != null && c.indice == m.cote) {
            m.echange.clicTiers(p, c);
        }
    }

    /** Le menu qu'un autre plugin ouvre par-dessus l'échange après un clic qu'il a pris : l'échange garde l'écran. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void ouverture(InventoryOpenEvent e) {
        Echange ech = plugin.echanges().de(e.getPlayer().getUniqueId());
        Echange.Cote c = ech == null ? null : ech.coteDe(e.getPlayer().getUniqueId());
        if (c != null && ech.ouvertureRefusee(c, e.getInventory())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void glisser(InventoryDragEvent e) {
        Menu m = menu(e.getView());
        if (m == null || !(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        if (!plugin.principal()) {
            e.setCancelled(true);
            return;
        }
        m.echange.glisser(p, e);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void fermeture(InventoryCloseEvent e) {
        Menu m = menu(e.getView());
        if (m == null || plugin.arret()) {
            return;
        }
        if (!(e.getPlayer() instanceof Player p) || !p.isConnected()) {
            return;
        }
        switch (e.getReason()) {
            // départ, mort et téléportation ont leur propre évènement
            case DISCONNECT, DEATH, TELEPORT -> {
                return;
            }
            default -> {
            }
        }
        Echange.Cote c = m.echange.cote(m.cote);
        if (e.getReason() == InventoryCloseEvent.Reason.OPEN_NEW && plugin.principal() && m.echange.remplace(p, c)) {
            return;
        }
        if (!m.echange.fermetureImprevue(c)) {
            return;
        }
        // annulé au tick suivant : un départ ferme le menu juste avant son propre évènement, qui annule alors avec la
        // bonne raison ; parti entre-temps, son départ a tout réglé
        p.getScheduler().run(plugin, t -> {
            if (p.isConnected()) {
                m.echange.ferme(c);
            }
        }, null);
    }

    // avant tout autre plugin (LOWEST) : l'offre est revenue dans l'inventaire quand les autres l'enregistrent
    @EventHandler(priority = EventPriority.LOWEST)
    public void depart(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        plugin.echanges().oublierDemandes(p.getUniqueId());
        Echange ech = plugin.echanges().aRendre(p.getUniqueId());
        if (ech != null) {
            ech.depart(p);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void mort(PlayerDeathEvent e) {
        annuler(e.getEntity(), Echange.Raison.MORT);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void degat(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && e.getFinalDamage() > 0 && plugin.reglages().annulerSiDegat) {
            annuler(p, Echange.Raison.DEGAT);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleportation(PlayerTeleportEvent e) {
        Location de = e.getFrom();
        Location a = e.getTo();
        if (de.getWorld() != a.getWorld() || de.distanceSquared(a) > 1.0) {
            annuler(e.getPlayer(), de.getWorld() != a.getWorld() ? Echange.Raison.MONDE : Echange.Raison.TELEPORTATION);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void monde(PlayerChangedWorldEvent e) {
        annuler(e.getPlayer(), Echange.Raison.MONDE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void mode(PlayerGameModeChangeEvent e) {
        if (!plugin.reglages().modes.contains(e.getNewGameMode())) {
            annuler(e.getPlayer(), Echange.Raison.MODE);
        }
    }

    private void annuler(Player p, Echange.Raison raison) {
        Echange ech = plugin.echanges().de(p.getUniqueId());
        if (ech != null) {
            ech.annuler(raison, p.getUniqueId());
        }
    }
}
