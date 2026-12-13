package org.Cry_Legende.sHEchange;

import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;

/**
 * Ce que devient un clic dans le menu d'échange. Le jeu ne touche jamais lui-même au haut du menu : tout clic qui y
 * arrive est annulé et refait par le plugin sur l'offre (les vrais objets), ou refusé. Seuls les clics dans
 * l'inventaire du joueur, qui ne déplacent que ses propres objets, sont laissés au jeu.
 */
final class Clics {

    private Clics() {
    }

    /** Où tombe le clic. */
    enum Zone {
        /** Une case d'objets du joueur. */
        MES_CASES,
        /** Une case qui montre l'offre de l'autre. */
        SES_CASES,
        BOUTON,
        DECOR,
        /** L'inventaire du joueur, en bas. */
        INVENTAIRE,
        /** Hors de la fenêtre. */
        DEHORS
    }

    enum Geste {
        /** Le jeu fait le clic lui-même (inventaire du joueur seulement). */
        LAISSER,
        /** Annulé, rien ne bouge. */
        REFUSER,
        /** Annulé sans le faire savoir (clic sur le décor, sur rien). */
        IGNORER,
        PRENDRE_TOUT,
        PRENDRE_MOITIE,
        PRENDRE_UN,
        POSER_TOUT,
        POSER_UN,
        ECHANGER_CURSEUR,
        /** Maj-clic dans l'inventaire : la pile va dans les cases du joueur. */
        AJOUTER,
        /** Maj-clic sur une case du joueur : la pile revient dans son inventaire. */
        RETIRER,
        BOUTON
    }

    /**
     * @param decompte compte à rebours en cours : plus aucun objet ne bouge dans le menu
     */
    static Geste decider(Zone zone, InventoryAction action, ClickType clic, boolean decompte) {
        // double clic : ramasserait aussi les objets du menu, ceux de l'autre compris
        if (action == InventoryAction.COLLECT_TO_CURSOR || clic == ClickType.DOUBLE_CLICK) {
            return Geste.REFUSER;
        }
        // clic du milieu (copie en créatif) : jamais
        if (clic == ClickType.MIDDLE || clic == ClickType.CREATIVE || action == InventoryAction.CLONE_STACK) {
            return Geste.REFUSER;
        }
        switch (zone) {
            case DEHORS:
                // lâcher ce qu'il tient au curseur : ses propres objets
                return action == InventoryAction.DROP_ALL_CURSOR || action == InventoryAction.DROP_ONE_CURSOR
                        ? Geste.LAISSER : Geste.IGNORER;
            case INVENTAIRE:
                if (action == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                    return decompte ? Geste.REFUSER : Geste.AJOUTER;
                }
                // tout le reste ne touche que l'inventaire du joueur et son curseur
                return Geste.LAISSER;
            case MES_CASES:
                if (decompte) {
                    return Geste.REFUSER;
                }
                return switch (action) {
                    case PICKUP_ALL -> Geste.PRENDRE_TOUT;
                    case PICKUP_HALF -> Geste.PRENDRE_MOITIE;
                    case PICKUP_ONE -> Geste.PRENDRE_UN;
                    case PLACE_ALL, PLACE_SOME -> Geste.POSER_TOUT;
                    case PLACE_ONE -> Geste.POSER_UN;
                    case SWAP_WITH_CURSOR -> Geste.ECHANGER_CURSEUR;
                    case MOVE_TO_OTHER_INVENTORY -> Geste.RETIRER;
                    case NOTHING -> Geste.IGNORER;
                    // touches numériques, F, Q sur une case, sacs : refusés
                    default -> Geste.REFUSER;
                };
            case BOUTON:
                return clic.isLeftClick() || clic.isRightClick() ? Geste.BOUTON : Geste.REFUSER;
            case SES_CASES:
                return action == InventoryAction.NOTHING ? Geste.IGNORER : Geste.REFUSER;
            default:
                return Geste.IGNORER;
        }
    }
}
