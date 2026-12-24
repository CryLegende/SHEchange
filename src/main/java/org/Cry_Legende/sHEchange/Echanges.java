package org.Cry_Legende.sHEchange;

import org.Cry_Legende.sHEchange.api.DemandeEchangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Les demandes et les échanges en cours. Les commandes arrivent sur le fil principal.
 */
final class Echanges {

    private final SHEchange plugin;
    private final NamespacedKey cleDemandes;
    private final Demandes demandes = new Demandes();
    /** Joueur → son échange ouvert. */
    private final Map<UUID, Echange> ouverts = new ConcurrentHashMap<>();
    /** Joueur → échange dont l'offre ne lui a pas encore été rendue (ouvert compris). */
    private final Map<UUID, Echange> aRendre = new ConcurrentHashMap<>();

    Echanges(SHEchange plugin) {
        this.plugin = plugin;
        this.cleDemandes = new NamespacedKey(plugin, "demandes");
    }

    /** L'échange ouvert de ce joueur, ou null. */
    Echange de(UUID joueur) {
        return ouverts.get(joueur);
    }

    /** L'échange dont ce joueur attend encore son offre (ouvert ou en train d'être annulé), ou null. */
    Echange aRendre(UUID joueur) {
        return aRendre.get(joueur);
    }

    int nombreOuverts() {
        return ouverts.size() / 2;
    }

    /**
     * Ceux dont ce joueur a une demande encore valable, « ;Tom;tom; » : encadrés, pour qu'un menu cherche « ;Tom; » sans trouver
     * « Tomas », et aussi en minuscules. Vide sans demande.
     */
    String demandesDe(java.util.UUID joueur) {
        StringBuilder noms = new StringBuilder();
        for (Demandes.Demande d : demandes.recues(joueur, System.nanoTime())) {
            noms.append(noms.isEmpty() ? ";" : "").append(d.nomDe()).append(';').append(d.nomDe().toLowerCase(java.util.Locale.ROOT)).append(';');
        }
        return noms.toString();
    }

    int nombreDemandes() {
        return demandes.nombre();
    }

    // ------------------------------------------------------------------ demandes coupées

    boolean accepteDemandes(Player p) {
        Byte b = p.getPersistentDataContainer().get(cleDemandes, PersistentDataType.BYTE);
        return b == null || b != 0;
    }

    /** Coupe ou rétablit les demandes du joueur ; rend vrai s'il les accepte maintenant. */
    boolean couper(Player p) {
        boolean accepte = !accepteDemandes(p);
        if (accepte) {
            p.getPersistentDataContainer().remove(cleDemandes);
        } else {
            p.getPersistentDataContainer().set(cleDemandes, PersistentDataType.BYTE, (byte) 0);
        }
        return accepte;
    }

    // ------------------------------------------------------------------ règles

    @SuppressWarnings("deprecation") // la métadonnée « vanished » est le seul repère commun des plugins de vanish
    static boolean cache(Player p) {
        for (MetadataValue v : p.getMetadata("vanished")) {
            if (v.asBoolean()) {
                return true;
            }
        }
        return false;
    }

    /** Clé du message qui dit pourquoi ce joueur ne peut pas échanger maintenant, null s'il peut. */
    private String empechement(Player p, boolean soi) {
        Reglages r = plugin.reglages();
        String suffixe = soi ? "-soi" : "-cible";
        if (ouverts.containsKey(p.getUniqueId()) || aRendre.containsKey(p.getUniqueId())) {
            return "refus.deja" + suffixe;
        }
        if (r.mondeInterdit(p.getWorld().getName())) {
            return "refus.monde" + suffixe;
        }
        if (!r.modes.contains(p.getGameMode())) {
            return "refus.mode" + suffixe;
        }
        if (p.isSleeping() || p.isDead()) {
            return "refus.occupe" + suffixe;
        }
        return null;
    }

    /** Clé du message si les deux joueurs sont trop loin l'un de l'autre, null sinon. */
    private String distance(Player a, Player b) {
        Reglages r = plugin.reglages();
        if (!a.getWorld().equals(b.getWorld())) {
            return r.memeMonde || r.distanceMax > 0 ? "refus.autre-monde" : null;
        }
        if (r.distanceMax > 0 && a.getLocation().distanceSquared(b.getLocation()) > (double) r.distanceMax * r.distanceMax) {
            return "refus.distance";
        }
        return null;
    }

    /** Le joueur en ligne et visible de ce nom, ou null (un joueur caché est « pas connecté »). */
    Player visible(Player pour, String nom) {
        Player p = Bukkit.getPlayerExact(nom);
        if (p == null) {
            p = Bukkit.getPlayer(nom);
        }
        if (p == null || cache(p) || (pour != null && !pour.canSee(p))) {
            return null;
        }
        return p;
    }

    // ------------------------------------------------------------------ demande, réponse

    /** /echange <joueur>. Fil principal. */
    void demander(Player de, String nom) {
        Textes t = plugin.textes();
        Reglages r = plugin.reglages();
        Player a = visible(de, nom);
        if (a == null) {
            t.envoyer(de, "refus.hors-ligne", "joueur", nom);
            return;
        }
        if (a.equals(de)) {
            t.envoyer(de, "refus.soi-meme");
            return;
        }
        long maintenant = System.nanoTime();
        // il nous l'a déjà demandé : c'est oui
        Demandes.Demande inverse = demandes.trouver(a.getUniqueId(), de.getUniqueId(), maintenant);
        if (inverse != null) {
            accepter(de, inverse);
            return;
        }
        if (cache(de)) {
            t.envoyer(de, "refus.cache-soi");
            return;
        }
        if (!accepteDemandes(de)) {
            t.envoyer(de, "refus.coupe-soi");
            return;
        }
        String e = empechement(de, true);
        if (e == null) {
            e = empechement(a, false);
        }
        if (e != null) {
            t.envoyer(de, e, "joueur", a.getName());
            return;
        }
        if (!a.hasPermission("shechange.use")) {
            t.envoyer(de, "refus.permission-cible", "joueur", a.getName());
            return;
        }
        if (!accepteDemandes(a)) {
            t.envoyer(de, "refus.coupe-cible", "joueur", a.getName());
            return;
        }
        String d = distance(de, a);
        if (d != null) {
            t.envoyer(de, d, "joueur", a.getName(), "distance", r.distanceMax);
            return;
        }
        if (demandes.trouver(de.getUniqueId(), a.getUniqueId(), maintenant) != null) {
            t.envoyer(de, "demande.deja-envoyee", "joueur", a.getName());
            return;
        }
        DemandeEchangeEvent ev = new DemandeEchangeEvent(de, a);
        Bukkit.getPluginManager().callEvent(ev);
        if (ev.isCancelled()) {
            return;
        }
        Demandes.Demande dm = demandes.ajouter(de.getUniqueId(), de.getName(), a.getUniqueId(), a.getName(), maintenant,
                TimeUnit.SECONDS.toNanos(r.expirationDemande));
        t.envoyer(de, "demande.envoyee", "joueur", a.getName());
        t.envoyer(a, "demande.recue", "joueur", de.getName());
        r.son("demande-recue").jouer(a);
        String recoit = a.getName();
        String demandeur = de.getName();
        if (!r.demandeCommandes.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> r.demandeCommandes.forEach(commande -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                    commande.replace("{joueur}", recoit).replace("{demandeur}", demandeur))));
        }
        // une seule tâche, à l'expiration : la demande encore là est retirée et les deux joueurs le savent
        de.getScheduler().runDelayed(plugin, tk -> expirer(dm), () -> demandes.retirer(dm), r.expirationDemande * 20L);
    }

    private void expirer(Demandes.Demande d) {
        if (!demandes.retirer(d)) {
            return;
        }
        plugin.textes().envoyer(Bukkit.getPlayer(d.de()), "demande.expiree-envoyeur", "joueur", d.nomA());
        plugin.textes().envoyer(Bukkit.getPlayer(d.a()), "demande.expiree-cible", "joueur", d.nomDe());
    }

    /** La demande reçue de ce joueur (nom null : la seule reçue). Prévient le joueur et rend null s'il n'y en a pas. */
    private Demandes.Demande choisir(Player a, String nom) {
        Textes t = plugin.textes();
        List<Demandes.Demande> recues = demandes.recues(a.getUniqueId(), System.nanoTime());
        if (recues.isEmpty()) {
            t.envoyer(a, "demande.aucune");
            return null;
        }
        if (nom == null) {
            if (recues.size() > 1) {
                t.envoyer(a, "demande.plusieurs");
                return null;
            }
            return recues.getFirst();
        }
        for (Demandes.Demande d : recues) {
            if (d.nomDe().equalsIgnoreCase(nom)) {
                return d;
            }
        }
        t.envoyer(a, "demande.aucune-de", "joueur", nom);
        return null;
    }

    /** /echange accepter [joueur]. Fil principal. */
    void accepter(Player a, String nom) {
        Demandes.Demande d = choisir(a, nom);
        if (d != null) {
            accepter(a, d);
        }
    }

    private void accepter(Player a, Demandes.Demande d) {
        Textes t = plugin.textes();
        Player de = Bukkit.getPlayer(d.de());
        if (de == null || cache(de)) {
            demandes.retirer(d);
            t.envoyer(a, "demande.parti", "joueur", d.nomDe());
            return;
        }
        String e = empechement(a, true);
        if (e == null) {
            e = empechement(de, false);
        }
        if (e == null) {
            e = distance(a, de);
        }
        if (e != null) {
            t.envoyer(a, e, "joueur", de.getName(), "distance", plugin.reglages().distanceMax);
            return;
        }
        if (!demandes.retirer(d)) {
            t.envoyer(a, "demande.aucune-de", "joueur", d.nomDe());
            return;
        }
        demandes.oublier(de.getUniqueId());
        demandes.oublier(a.getUniqueId());
        Echange ech = new Echange(plugin, de, a);
        for (UUID id : new UUID[]{de.getUniqueId(), a.getUniqueId()}) {
            ouverts.put(id, ech);
            aRendre.put(id, ech);
        }
        ech.ouvrir();
    }

    /** /echange refuser [joueur]. Fil principal. */
    void refuser(Player a, String nom) {
        Demandes.Demande d = choisir(a, nom);
        if (d == null || !demandes.retirer(d)) {
            return;
        }
        plugin.textes().envoyer(a, "demande.refusee", "joueur", d.nomDe());
        Player de = Bukkit.getPlayer(d.de());
        plugin.textes().envoyer(de, "demande.refusee-par", "joueur", d.nomA());
        plugin.reglages().son("annule").jouer(de);
    }

    /** Noms des joueurs qui ont fait une demande à celui-ci (complétion). */
    List<String> demandeurs(Player a) {
        List<String> out = new ArrayList<>();
        for (Demandes.Demande d : demandes.recues(a.getUniqueId(), System.nanoTime())) {
            out.add(d.nomDe());
        }
        return out;
    }

    void oublierDemandes(UUID joueur) {
        demandes.oublier(joueur);
    }

    // ------------------------------------------------------------------ suivi des échanges

    /** L'échange est fini (fait ou annulé) : il n'est plus ouvert pour personne. */
    void termine(Echange e) {
        for (int i = 0; i < 2; i++) {
            ouverts.remove(e.cote(i).id, e);
        }
    }

    /** L'offre de ce joueur lui a été rendue (ou donnée à l'autre). */
    void rendu(UUID joueur, Echange e) {
        aRendre.remove(joueur, e);
    }

    /** Arrêt du serveur ou rechargement du plugin : tout est annulé et rendu tout de suite. Fil principal. */
    void arreterTout() {
        for (Echange e : new ArrayList<>(aRendre.values())) {
            e.annuler(Echange.Raison.ARRET, null);
            for (int i = 0; i < 2; i++) {
                e.rendre(e.cote(i));
            }
        }
        ouverts.clear();
        aRendre.clear();
        demandes.vider();
    }
}
