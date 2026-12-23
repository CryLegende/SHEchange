package org.Cry_Legende.sHEchange;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Les derniers échanges d'un joueur (/echange historique) : la liste de ceux qui sont allés au bout, puis les deux côtés de
 * celui qu'il choisit, aux mêmes places que dans le menu d'échange. Tout est lu dans le journal, hors du fil principal, et
 * tout est copie : aucun clic ne sort un objet de ces menus.
 */
final class Historique implements Listener {

    private static final int TAILLE = 54;
    private static final int PAR_PAGE = 45;
    private static final int PRECEDENT = 45;
    private static final int BAS = 49;
    private static final int SUIVANT = 53;

    /** Un menu ouvert : la liste (échange de chaque case), ou le détail d'un échange. */
    private static final class Ecran implements InventoryHolder {
        final UUID joueur;
        final List<Journal.Ligne> echanges;
        final int page;
        final boolean detail;
        final Map<Integer, Long> cases = new HashMap<>();
        Inventory inventaire;

        Ecran(UUID joueur, List<Journal.Ligne> echanges, int page, boolean detail) {
            this.joueur = joueur;
            this.echanges = echanges;
            this.page = page;
            this.detail = detail;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventaire;
        }
    }

    private final SHEchange plugin;
    /** Joueurs dont une lecture est en cours : une seule à la fois par joueur. */
    private final Set<UUID> lectures = ConcurrentHashMap.newKeySet();

    Historique(SHEchange plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ ouverture

    /** /echange historique : lit les derniers échanges du joueur puis ouvre la liste. Fil principal. */
    void ouvrir(Player p, int page) {
        UUID id = p.getUniqueId();
        if (!lectures.add(id)) {
            return;
        }
        Reglages r = plugin.reglages();
        long depuis = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(r.joursHistorique);
        plugin.journal().derniers(id, depuis, r.maximumHistorique,
                lignes -> repondre(p, () -> liste(p, lignes, page)),
                () -> repondre(p, () -> plugin.textes().envoyer(p, "admin.base-injoignable")));
    }

    private void repondre(Player p, Runnable suite) {
        plugin.surFilPrincipal(() -> {
            lectures.remove(p.getUniqueId());
            // un échange commencé entre-temps garde l'écran
            if (p.isOnline() && plugin.echanges().de(p.getUniqueId()) == null) {
                suite.run();
            }
        });
    }

    private void liste(Player p, List<Journal.Ligne> echanges, int voulue) {
        int page = Math.max(0, Math.min(voulue, (echanges.size() - 1) / PAR_PAGE));
        Textes t = plugin.textes();
        Ecran e = new Ecran(p.getUniqueId(), echanges, page, false);
        e.inventaire = Bukkit.createInventory(e, TAILLE, t.texte("historique.titre"));
        decorer(e.inventaire, PAR_PAGE);
        SimpleDateFormat df = new SimpleDateFormat(plugin.reglages().formatDate, Locale.FRANCE);
        for (int i = 0; i < PAR_PAGE && page * PAR_PAGE + i < echanges.size(); i++) {
            Journal.Ligne l = echanges.get(page * PAR_PAGE + i);
            e.inventaire.setItem(i, icone(l, p.getUniqueId(), df));
            e.cases.put(i, l.id());
        }
        if (echanges.isEmpty()) {
            Reglages r = plugin.reglages();
            e.inventaire.setItem(22, bouton(Material.PAPER, "historique.vide", "jours", r.joursHistorique));
        }
        if (page > 0) {
            e.inventaire.setItem(PRECEDENT, bouton(Material.ARROW, "historique.precedente"));
        }
        if ((page + 1) * PAR_PAGE < echanges.size()) {
            e.inventaire.setItem(SUIVANT, bouton(Material.ARROW, "historique.suivante"));
        }
        e.inventaire.setItem(BAS, bouton(Material.BARRIER, "historique.fermer"));
        p.openInventory(e.inventaire);
    }

    /** Un échange dans la liste : la tête de l'autre joueur, la date, ce que chacun a donné. */
    private ItemStack icone(Journal.Ligne l, UUID moi, SimpleDateFormat df) {
        boolean premier = moi.equals(l.joueur1());
        ItemStack it = tete(premier ? l.joueur2() : l.joueur1(), premier ? l.nom2() : l.nom1());
        Textes t = plugin.textes();
        Object[] valeurs = {"joueur", premier ? l.nom2() : l.nom1(), "date", df.format(new Date(l.debut())), "id", l.id()};
        List<Component> lore = new ArrayList<>();
        for (String brute : t.lignesBrutes("historique.echange.lore", valeurs)) {
            switch (brute.strip()) {
                case "{donne}" -> lore.addAll(premier ? resume(l.argent1(), l.exp1(), l.resume1()) : resume(l.argent2(), l.exp2(), l.resume2()));
                case "{recu}" -> lore.addAll(premier ? resume(l.argent2(), l.exp2(), l.resume2()) : resume(l.argent1(), l.exp1(), l.resume1()));
                default -> lore.add(Textes.sansItalique(t.lire(brute)));
            }
        }
        ItemMeta m = it.getItemMeta();
        m.displayName(t.nom("historique.echange.nom", valeurs));
        m.lore(lore);
        it.setItemMeta(m);
        return it;
    }

    /** Ce qu'un joueur a donné, une ligne par chose ; au-delà de quelques objets, le reste est compté. */
    private List<Component> resume(BigDecimal argent, long exp, String resume) {
        Textes t = plugin.textes();
        List<Component> out = new ArrayList<>();
        if (argent != null && argent.signum() > 0) {
            out.add(t.nom("historique.lignes.argent", "montant", Montants.nombre(argent.doubleValue())));
        }
        if (exp > 0) {
            out.add(t.nom("historique.lignes.exp", "montant", Montants.nombre(exp)));
        }
        List<ObjetNote> objets = ObjetNote.lire(resume);
        int max = plugin.reglages().objetsNommes;
        // une ligne de plus vaut mieux que « et 1 autre »
        int montres = objets.size() <= max + 1 ? objets.size() : max;
        for (ObjetNote o : objets.subList(0, montres)) {
            out.add(Textes.sansItalique(t.texte("historique.lignes.objet", nom(o), "quantite", Montants.nombre(o.quantite()))));
        }
        if (montres < objets.size()) {
            out.add(t.nom("historique.lignes.autres", "nombre", objets.size() - montres));
        }
        if (out.isEmpty()) {
            out.add(t.nom("historique.lignes.rien"));
        }
        return out;
    }

    private static Component nom(ObjetNote o) {
        if (o.nom() != null) {
            return Component.text(o.nom());
        }
        Material m = Material.matchMaterial(o.matiere());
        return m == null ? Component.text(o.matiere()) : Component.translatable(m);
    }

    // ------------------------------------------------------------------ détail

    private void detail(Player p, Ecran liste, long id) {
        UUID moi = p.getUniqueId();
        if (!lectures.add(moi)) {
            return;
        }
        plugin.journal().detail(id, l -> repondre(p, () -> {
            // seul un joueur de l'échange le voit
            if (l != null && l.fait() && (moi.equals(l.joueur1()) || moi.equals(l.joueur2()))) {
                montrer(p, liste, l);
            }
        }), () -> repondre(p, () -> plugin.textes().envoyer(p, "admin.base-injoignable")));
    }

    /** Les deux côtés d'un échange, aux places du menu d'échange : à gauche ce que le joueur a donné, à droite ce qu'il a reçu. */
    private void montrer(Player p, Ecran liste, Journal.Ligne l) {
        Reglages r = plugin.reglages();
        Textes t = plugin.textes();
        boolean premier = p.getUniqueId().equals(l.joueur1());
        String autre = premier ? l.nom2() : l.nom1();
        Ecran e = new Ecran(p.getUniqueId(), liste.echanges, liste.page, true);
        e.inventaire = Bukkit.createInventory(e, TAILLE, t.texte("historique.titre-detail", "joueur", autre));
        decorer(e.inventaire, 0);
        for (int i = 0; i < r.casesJoueur.length; i++) {
            e.inventaire.setItem(r.casesJoueur[i], null);
            e.inventaire.setItem(r.casesPartenaire[i], null);
        }
        String date = new SimpleDateFormat(r.formatDate, Locale.FRANCE).format(new Date(l.debut()));
        Object[] valeurs = {"joueur", autre, "date", date, "id", l.id()};
        e.inventaire.setItem(r.statut.caseMenu(), bouton(Material.RED_STAINED_GLASS_PANE, "historique.donne", valeurs));
        e.inventaire.setItem(r.statutPartenaire.caseMenu(), bouton(Material.LIME_STAINED_GLASS_PANE, "historique.recu", valeurs));
        ItemStack tete = tete(premier ? l.joueur2() : l.joueur1(), autre);
        ItemMeta m = tete.getItemMeta();
        m.displayName(t.nom("historique.date.nom", valeurs));
        m.lore(t.lore("historique.date.lore", valeurs));
        tete.setItemMeta(m);
        e.inventaire.setItem(r.annuler.caseMenu(), tete);
        poser(e.inventaire, r.casesJoueur, r.boutonArgent, r.boutonExp, premier ? l.argent1() : l.argent2(), premier ? l.exp1() : l.exp2(),
                premier ? l.objets1() : l.objets2(), premier ? l.resume1() : l.resume2());
        poser(e.inventaire, r.casesPartenaire, r.argentPartenaire, r.expPartenaire, premier ? l.argent2() : l.argent1(),
                premier ? l.exp2() : l.exp1(), premier ? l.objets2() : l.objets1(), premier ? l.resume2() : l.resume1());
        e.inventaire.setItem(BAS, bouton(Material.PAPER, "historique.retour"));
        p.openInventory(e.inventaire);
    }

    private void poser(Inventory inv, int[] cases, Reglages.Bouton argent, Reglages.Bouton exp, BigDecimal montant, long points,
                       byte[] objets, String resume) {
        if (montant != null && montant.signum() > 0) {
            inv.setItem(argent.caseMenu(), bouton(argent.matiere(), "historique.argent", "montant", Montants.nombre(montant.doubleValue())));
        }
        if (points > 0) {
            inv.setItem(exp.caseMenu(), bouton(exp.matiere(), "historique.exp", "montant", Montants.nombre(points)));
        }
        int i = 0;
        for (ItemStack o : objets(objets, resume)) {
            if (i >= cases.length) {
                break;
            }
            inv.setItem(cases[i++], o);
        }
    }

    /** Les objets donnés : les vrais, sinon (échange noté en texte seulement) la matière, la quantité et le nom. */
    private List<ItemStack> objets(byte[] octets, String resume) {
        List<ItemStack> out = new ArrayList<>();
        if (octets != null) {
            try {
                for (ItemStack o : ItemStack.deserializeItemsFromBytes(octets)) {
                    if (o != null && !o.isEmpty()) {
                        out.add(o);
                    }
                }
                return out;
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Objets d'un échange illisibles, montrés en texte : " + e.getMessage());
                out.clear();
            }
        }
        for (ObjetNote o : ObjetNote.lire(resume)) {
            Material m = Material.matchMaterial(o.matiere());
            boolean connue = m != null && m.isItem() && !m.isAir();
            ItemStack pile = new ItemStack(connue ? m : Material.PAPER);
            if (o.nom() != null || !connue) {
                ItemMeta meta = pile.getItemMeta();
                meta.displayName(Textes.sansItalique(Component.text(o.nom() != null ? o.nom() : o.matiere())));
                pile.setItemMeta(meta);
            }
            int taille = Math.max(1, pile.getMaxStackSize());
            for (int reste = o.quantite(); reste > 0 && out.size() < TAILLE; reste -= taille) {
                out.add(pile.asQuantity(Math.min(taille, reste)));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ objets des menus

    private ItemStack bouton(Material m, String cle, Object... valeurs) {
        Textes t = plugin.textes();
        return Menu.icone(m, 1, t.nom(cle + ".nom", valeurs), t.lore(cle + ".lore", valeurs));
    }

    /** Décor de toutes les cases à partir de « debut », sans infobulle. */
    private void decorer(Inventory inv, int debut) {
        ItemStack decor = Menu.decor(plugin.reglages().decor);
        for (int i = debut; i < TAILLE; i++) {
            inv.setItem(i, decor);
        }
    }

    private ItemStack tete(UUID joueur, String nom) {
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        if (joueur == null) {
            return it;
        }
        SkullMeta m = (SkullMeta) it.getItemMeta();
        Player enLigne = Bukkit.getPlayer(joueur);
        if (enLigne != null) {
            m.setPlayerProfile(enLigne.getPlayerProfile());
        } else if (plugin.getServer().getPluginManager().isPluginEnabled("SHSkins")) {
            try {
                LienSkins.appliquer(m, joueur, nom);
            } catch (RuntimeException | LinkageError e) {
                // sans skin connu : la tête par défaut
            }
        }
        it.setItemMeta(m);
        return it;
    }

    // ------------------------------------------------------------------ clics

    @EventHandler(priority = EventPriority.LOW)
    public void clic(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Ecran ecran)) {
            return;
        }
        e.setCancelled(true);
        int i = e.getRawSlot();
        if (!(e.getWhoClicked() instanceof Player p) || i < 0 || i >= TAILLE || !p.getUniqueId().equals(ecran.joueur)
                || !(e.isLeftClick() || e.isRightClick())) {
            return;
        }
        if (ecran.detail) {
            if (i == BAS) {
                page(p, () -> liste(p, ecran.echanges, ecran.page));
            }
            return;
        }
        Long id = ecran.cases.get(i);
        if (id != null) {
            page(p, () -> detail(p, ecran, id));
        } else if (i == BAS) {
            auTickSuivant(p, p::closeInventory);
        } else if (i == PRECEDENT && ecran.page > 0) {
            page(p, () -> liste(p, ecran.echanges, ecran.page - 1));
        } else if (i == SUIVANT && (ecran.page + 1) * PAR_PAGE < ecran.echanges.size()) {
            page(p, () -> liste(p, ecran.echanges, ecran.page + 1));
        }
    }

    private void page(Player p, Runnable suite) {
        plugin.reglages().son("page").jouer(p);
        auTickSuivant(p, suite);
    }

    /** Un inventaire ne s'ouvre ni ne se ferme pendant le traitement d'un clic. */
    private void auTickSuivant(Player p, Runnable suite) {
        p.getScheduler().run(plugin, t -> suite.run(), null);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void glisser(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Ecran) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void depart(PlayerQuitEvent e) {
        lectures.remove(e.getPlayer().getUniqueId());
    }

    /** Arrêt ou rechargement du plugin : un menu resté ouvert ne serait plus protégé. */
    void fermerTout() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Ecran) {
                p.closeInventory();
            }
        }
    }
}
