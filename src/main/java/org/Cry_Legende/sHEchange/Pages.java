package org.Cry_Legende.sHEchange;

import org.bukkit.entity.Player;

/**
 * Les pages d'inventaire d'un joueur (SHInventoryPages). Cette interface ne cite aucune classe de SHInventoryPages : sans
 * lui, {@link LienPages} n'est jamais chargée et personne n'a d'autre page.
 */
interface Pages {

    /** Page portée, ou 0 si le joueur ne peut pas changer de page ici. */
    int portee(Player joueur);

    /** Nombre de pages du joueur, ou 0 s'il ne peut pas en changer ici. */
    int nombre(Player joueur);

    Pages AUCUNE = new Pages() {
        @Override
        public int portee(Player joueur) {
            return 0;
        }

        @Override
        public int nombre(Player joueur) {
            return 0;
        }
    };

    /** La page qui suit (ou précède) la page portée, en boucle, comme l'objet des pages dans l'inventaire. */
    static int voisine(int portee, int nombre, boolean suivante) {
        return suivante ? portee % nombre + 1 : (portee + nombre - 2) % nombre + 1;
    }
}
