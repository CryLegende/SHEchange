package org.Cry_Legende.sHEchange.api;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * Un joueur va envoyer une demande d'échange à un autre (commande /echange). Lancé sur le fil principal, une fois
 * toutes les règles de SHEchange passées, juste avant que la demande parte. Annulé, la demande ne part pas et SHEchange
 * n'envoie aucun message : le plugin qui annule prévient lui-même le joueur.
 */
public final class DemandeEchangeEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player demandeur;
    private final Player cible;
    private boolean annule;

    public DemandeEchangeEvent(@NotNull Player demandeur, @NotNull Player cible) {
        this.demandeur = demandeur;
        this.cible = cible;
    }

    /** Le joueur qui envoie la demande. */
    public @NotNull Player getDemandeur() {
        return demandeur;
    }

    /** Le joueur qui la recevrait. */
    public @NotNull Player getCible() {
        return cible;
    }

    @Override
    public boolean isCancelled() {
        return annule;
    }

    @Override
    public void setCancelled(boolean annule) {
        this.annule = annule;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
