package org.Cry_Legende.sHEchange;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * %shechange_demandes% : on si le joueur accepte les demandes d'échange, off s'il les a coupées. %shechange_demandes_par% : ceux
 * dont il a une demande encore valable, « ;Tom;tom; » (vide sans demande). Seule classe qui touche à PlaceholderAPI : sans lui
 * elle n'est jamais chargée.
 */
final class LienPlaceholders extends PlaceholderExpansion {

    private final SHEchange plugin;

    private LienPlaceholders(SHEchange plugin) {
        this.plugin = plugin;
    }

    /** Déclare les variables à PlaceholderAPI ; rend de quoi les retirer à l'arrêt du plugin. */
    static Runnable ouvrir(SHEchange plugin) {
        LienPlaceholders lien = new LienPlaceholders(plugin);
        lien.register();
        return lien::unregister;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "shechange";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Cry_Legende";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer joueur, @NotNull String params) {
        Player p = joueur == null ? null : joueur.getPlayer();
        if (p == null) {
            return null;
        }
        return switch (params.toLowerCase(java.util.Locale.ROOT)) {
            case "demandes" -> plugin.echanges().accepteDemandes(p) ? "on" : "off";
            case "demandes_par" -> plugin.echanges().demandesDe(p.getUniqueId());
            default -> null;
        };
    }
}
