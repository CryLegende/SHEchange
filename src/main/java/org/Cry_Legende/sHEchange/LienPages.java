package org.Cry_Legende.sHEchange;

import org.Cry_Legende.sHInventoryPages.api.ISHInventoryPagesAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Seule classe qui touche à SHInventoryPages, chargée seulement s'il est installé. L'API est relue à chaque appel :
 * SHInventoryPages remplace son instance quand il est rechargé. Fil principal.
 */
final class LienPages implements Pages {

    private LienPages() {
    }

    /** Point d'entrée : la classe n'est résolue qu'à cet appel, donc jamais sans SHInventoryPages. */
    static Pages ouvrir() {
        if (api() == null) {
            throw new IllegalStateException("API de SHInventoryPages absente du ServicesManager");
        }
        return new LienPages();
    }

    private static ISHInventoryPagesAPI api() {
        return Bukkit.getServicesManager().load(ISHInventoryPagesAPI.class);
    }

    @Override
    public int portee(Player joueur) {
        ISHInventoryPagesAPI api = api();
        return api == null || !api.arePagesOpen(joueur) ? 0 : api.getCurrentPage(joueur);
    }

    @Override
    public int nombre(Player joueur) {
        ISHInventoryPagesAPI api = api();
        return api == null || !api.arePagesOpen(joueur) ? 0 : api.getMaxPages(joueur);
    }
}
