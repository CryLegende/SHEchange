package org.Cry_Legende.sHEchange;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.milkbowl.vault.economy.Economy;
import org.Cry_Legende.socle.Dons;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Un échange entre deux joueurs. Côté 0 : celui qui a fait la demande, côté 1 : celui qui l'a acceptée.
 * <p>
 * Fils : tout ce qui change l'échange est verrouillé sur lui (synchronized). Les clics, le compte à rebours, la fin et
 * les tâches arrivent sur le fil principal, qui ne tourne jamais en même temps que les mondes : il peut toucher aux
 * inventaires des deux joueurs. Un évènement venu d'un fil de monde (dégât, téléportation, mort) ne touche qu'au
 * joueur concerné et confie le reste au fil principal par l'ordonnanceur du joueur.
 * <p>
 * Objets : l'offre de chaque côté garde les vrais objets jusqu'à la fin. Annulé, chaque côté est « rendu » une seule
 * fois (drapeau {@link Cote#rendu}), sur le fil de son joueur ; tant qu'il ne l'est pas, le gestionnaire garde
 * l'échange au nom du joueur, et son départ le rend sur-le-champ.
 */
final class Echange {

    enum Raison {
        BOUTON("bouton"), FERME("ferme"), MENU("menu"), DECONNEXION("deconnexion"), MORT("mort"), DEGAT("degat"),
        TELEPORTATION("teleportation"), MONDE("monde"), MODE("mode"), ARRET("arret"), STAFF("staff");

        final String cle;

        Raison(String cle) {
            this.cle = cle;
        }
    }

    enum Phase { OUVERT, FINI, ANNULE }

    final class Cote {
        final int indice;
        final UUID id;
        final String nom;
        final Offre<ItemStack> offre;
        BigDecimal argent = BigDecimal.ZERO;
        long exp;
        Menu menu;
        /** Le plugin ferme lui-même le menu (saisie d'un montant, fin) : la fermeture n'annule rien. */
        boolean fermetureAttendue;
        /** Le joueur écrit un montant : son menu est fermé, l'échange continue. Numéro de la saisie en cours, 0 sinon. */
        int saisie;
        /** Ses objets lui ont été rendus (annulé) ou donnés à l'autre (fait). */
        boolean rendu;
        /** Son menu s'est fermé de lui-même (l'annulation vient de là) : rien à refermer. */
        boolean menuFerme;
        /** Tick du dernier clic de son inventaire qu'un autre plugin a pris pour lui (l'objet des pages d'inventaire). */
        int clicTiers = Integer.MIN_VALUE;
        /** Ce clic a ouvert un autre menu : il est refusé et le menu de l'échange revient au tick suivant. */
        boolean aRouvrir;

        Cote(int indice, Player p) {
            this.indice = indice;
            this.id = p.getUniqueId();
            this.nom = p.getName();
            this.offre = new Offre<>(reglages.casesJoueur.length, OBJETS);
        }

        Player joueur() {
            return Bukkit.getPlayer(id);
        }

        boolean vide() {
            return offre.vide() && argent.signum() == 0 && exp == 0;
        }
    }

    /** Les objets du jeu pour {@link Offre}. */
    static final Offre.Objets<ItemStack> OBJETS = new Offre.Objets<>() {
        @Override
        public int quantite(ItemStack o) {
            return o.getAmount();
        }

        @Override
        public int pileMax(ItemStack o) {
            return Math.max(1, o.getMaxStackSize());
        }

        @Override
        public boolean pareils(ItemStack a, ItemStack b) {
            return a.isSimilar(b);
        }

        @Override
        public ItemStack copie(ItemStack o, int quantite) {
            ItemStack c = o.clone();
            c.setAmount(quantite);
            return c;
        }
    };

    final SHEchange plugin;
    final Reglages reglages;
    final Etat etat = new Etat();
    final long debut = System.currentTimeMillis();
    private final Cote[] cotes = new Cote[2];
    private Phase phase = Phase.OUVERT;
    private ScheduledTask tache;
    private int numeroSaisie;

    Echange(SHEchange plugin, Player demandeur, Player cible) {
        this.plugin = plugin;
        this.reglages = plugin.reglages();
        cotes[0] = new Cote(0, demandeur);
        cotes[1] = new Cote(1, cible);
    }

    Cote cote(int i) {
        return cotes[i];
    }

    /** Le côté de ce joueur, ou null. */
    Cote coteDe(UUID id) {
        return cotes[0].id.equals(id) ? cotes[0] : cotes[1].id.equals(id) ? cotes[1] : null;
    }

    synchronized Phase phase() {
        return phase;
    }

    boolean argentPossible() {
        return reglages.argent && plugin.economie() != null;
    }

    // ------------------------------------------------------------------ ouverture

    /** Ouvre le menu chez les deux joueurs. Fil principal. */
    synchronized void ouvrir() {
        for (Cote c : cotes) {
            c.menu = new Menu(this, c.indice, plugin.textes().texte("menu.titre", "joueur", cotes[1 - c.indice].nom));
            c.menu.dessiner();
        }
        for (Cote c : cotes) {
            Player p = c.joueur();
            if (!afficher(p, c)) {
                annuler(Raison.MENU, null);
                return;
            }
            reglages.son("debut").jouer(p);
        }
    }

    /** Ouvre le menu du joueur ; faux si un autre plugin l'a refusé (le joueur ne serait pas dans l'échange qu'il voit). */
    private boolean afficher(Player p, Cote c) {
        if (p == null || !p.isOnline()) {
            return false;
        }
        p.openInventory(c.menu.getInventory());
        return p.getOpenInventory().getTopInventory().getHolder(false) == c.menu;
    }

    private void dessiner() {
        for (Cote c : cotes) {
            if (c.menu != null) {
                c.menu.dessiner();
            }
        }
    }

    // ------------------------------------------------------------------ clics

    /** Un clic dans le menu (ou dans l'inventaire du joueur pendant que le menu est ouvert). Fil principal. */
    synchronized void clic(Player p, Cote c, InventoryClickEvent e) {
        if (phase != Phase.OUVERT) {
            e.setCancelled(true);
            return;
        }
        int brut = e.getRawSlot();
        Clics.Zone zone;
        if (e.getSlotType() == InventoryType.SlotType.OUTSIDE || brut < 0) {
            zone = Clics.Zone.DEHORS;
        } else if (brut < Reglages.TAILLE_MENU) {
            zone = reglages.zones[brut];
        } else {
            zone = Clics.Zone.INVENTAIRE;
        }
        Clics.Geste geste = Clics.decider(zone, e.getAction(), e.getClick(), etat.decompte());
        if (geste == Clics.Geste.LAISSER) {
            return;
        }
        e.setCancelled(true);
        int i = zone == Clics.Zone.MES_CASES ? reglages.indices[brut] : -1;
        ItemStack curseur = p.getItemOnCursor();
        boolean curseurVide = curseur.isEmpty();
        switch (geste) {
            case REFUSER -> reglages.son("refus").jouer(p);
            case PRENDRE_TOUT, PRENDRE_MOITIE, PRENDRE_UN -> {
                ItemStack o = c.offre.objet(i);
                if (o == null || !curseurVide) {
                    return;
                }
                int n = geste == Clics.Geste.PRENDRE_TOUT ? o.getAmount()
                        : geste == Clics.Geste.PRENDRE_MOITIE ? (o.getAmount() + 1) / 2 : 1;
                p.setItemOnCursor(c.offre.prendre(i, n));
                changement();
            }
            case POSER_TOUT, POSER_UN -> {
                if (curseurVide) {
                    return;
                }
                int avant = curseur.getAmount();
                ItemStack reste = c.offre.poser(i, curseur.clone(), geste == Clics.Geste.POSER_UN ? 1 : avant);
                if (reste != null && reste.getAmount() == avant) {
                    return;
                }
                p.setItemOnCursor(reste);
                changement();
            }
            case ECHANGER_CURSEUR -> {
                if (curseurVide || c.offre.objet(i) == null) {
                    return;
                }
                ItemStack pose = curseur.clone();
                ItemStack ancien = c.offre.echanger(i, pose);
                if (ancien == pose) {
                    return;
                }
                p.setItemOnCursor(ancien);
                changement();
            }
            case AJOUTER -> ajouter(p, c, e);
            case RETIRER -> retirer(p, c, i);
            case BOUTON -> bouton(p, c, brut, e.getClick());
            default -> {
                // IGNORER
            }
        }
    }

    /** Maj-clic dans l'inventaire : la pile part dans les cases du joueur, autant qu'il en tient. */
    private void ajouter(Player p, Cote c, InventoryClickEvent e) {
        Inventory inv = e.getClickedInventory();
        if (!(inv instanceof PlayerInventory) || inv.getHolder() != p) {
            return;
        }
        ItemStack pile = inv.getItem(e.getSlot());
        if (pile == null || pile.isEmpty()) {
            return;
        }
        int n = c.offre.place(pile);
        if (n <= 0) {
            reglages.son("refus").jouer(p);
            return;
        }
        ItemStack reste = c.offre.ajouter(OBJETS.copie(pile, n));
        if (reste != null) {
            // impossible : place() a compté ce qui entre ; rien n'est retiré de l'inventaire pour ce qui n'est pas entré
            n -= reste.getAmount();
        }
        inv.setItem(e.getSlot(), pile.getAmount() - n <= 0 ? null : OBJETS.copie(pile, pile.getAmount() - n));
        changement();
    }

    /** Maj-clic sur une case du joueur : la pile revient dans son inventaire, le reste reste dans la case. */
    private void retirer(Player p, Cote c, int i) {
        ItemStack pile = c.offre.prendre(i, Integer.MAX_VALUE);
        if (pile == null) {
            return;
        }
        Map<Integer, ItemStack> restes = p.getInventory().addItem(pile.clone());
        int reste = 0;
        for (ItemStack r : restes.values()) {
            reste += r.getAmount();
        }
        if (reste > 0) {
            c.offre.remettre(i, OBJETS.copie(pile, reste));
        }
        if (reste == pile.getAmount()) {
            plugin.textes().envoyer(p, "menu.inventaire-plein");
            reglages.son("refus").jouer(p);
            return;
        }
        changement();
    }

    /**
     * Glisser sur plusieurs cases : refusé dès qu'une case du menu est touchée (le jeu change lui-même un glisser sur
     * une seule case en simple clic). Dans l'inventaire du joueur seul, laissé au jeu. Fil principal.
     */
    void glisser(Player p, InventoryDragEvent e) {
        for (int brut : e.getRawSlots()) {
            if (brut < Reglages.TAILLE_MENU) {
                e.setCancelled(true);
                reglages.son("refus").jouer(p);
                return;
            }
        }
    }

    /** Une offre a changé : plus personne n'est prêt, le compte à rebours s'arrête, les deux menus suivent. */
    private void changement() {
        if (etat.offreChangee()) {
            arreterTache();
            for (Cote x : cotes) {
                reglages.son("decompte-arrete").jouer(x.joueur());
            }
        }
        dessiner();
    }

    private void bouton(Player p, Cote c, int caseMenu, ClickType clic) {
        if (caseMenu == reglages.statut.caseMenu()) {
            basculerPret(p, c);
        } else if (caseMenu == reglages.annuler.caseMenu()) {
            annuler(Raison.BOUTON, c.id);
        } else if (caseMenu == reglages.boutonArgent.caseMenu() && argentPossible()) {
            saisir(p, c, "argent");
        } else if (caseMenu == reglages.boutonExp.caseMenu() && reglages.exp) {
            saisir(p, c, "exp");
        } else if (reglages.boutonPages != null && caseMenu == reglages.boutonPages.caseMenu()) {
            changerPage(p, c, clic.isRightClick() == reglages.droitSuivante);
        }
    }

    /**
     * Porte la page d'inventaire suivante ou précédente par la commande de config, comme l'objet des pages dans l'inventaire
     * du bas. L'offre est gardée par l'échange, pas par l'inventaire : elle ne bouge pas, et personne ne cesse d'être prêt.
     */
    private void changerPage(Player p, Cote c, boolean suivante) {
        int nombre = plugin.pages().nombre(p);
        int portee = nombre < 2 ? 0 : plugin.pages().portee(p);
        if (portee >= 1 && !reglages.commandePages.isEmpty()) {
            p.performCommand(reglages.commandePages.replace("{page}", String.valueOf(Pages.voisine(portee, nombre, suivante))));
        }
        c.menu.dessiner();
    }

    private void basculerPret(Player p, Cote c) {
        if (!etat.pret(c.indice)) {
            if (cotes[0].vide() && cotes[1].vide()) {
                plugin.textes().envoyer(p, "menu.offre-vide");
                reglages.son("refus").jouer(p);
                return;
            }
            String manque = manque(c, p);
            if (manque != null) {
                plugin.textes().envoyer(p, manque, "solde", solde(c, p, manque));
                reglages.son("refus").jouer(p);
                return;
            }
        }
        boolean etaitDecompte = etat.decompte();
        boolean part = etat.basculer(c.indice, reglages.repetitions);
        reglages.son("clic").jouer(p);
        if (part) {
            lancerDecompte();
        } else if (etaitDecompte && !etat.decompte()) {
            arreterTache();
            for (Cote x : cotes) {
                reglages.son("decompte-arrete").jouer(x.joueur());
            }
        }
        dessiner();
    }

    /** Clé du message si le joueur n'a plus ce qu'il offre (argent, EXP), null s'il l'a. */
    private String manque(Cote c, Player p) {
        if (c.exp > 0 && Experience.total(p) < c.exp) {
            return "menu.plus-assez-exp";
        }
        Economy eco = plugin.economie();
        if (c.argent.signum() > 0 && (eco == null || !eco.has(p, c.argent.doubleValue()))) {
            return "menu.plus-assez-argent";
        }
        return null;
    }

    private String solde(Cote c, Player p, String manque) {
        if (manque.endsWith("exp")) {
            return Montants.nombre(Experience.total(p));
        }
        Economy eco = plugin.economie();
        return Montants.nombre(eco == null ? 0 : eco.getBalance(p));
    }

    // ------------------------------------------------------------------ montants

    /** Ferme le menu du joueur et lui demande le montant (SHCoins ou EXP). L'échange continue pendant la saisie. */
    private void saisir(Player p, Cote c, String sorte) {
        if (etat.decompte()) {
            reglages.son("refus").jouer(p);
            return;
        }
        reglages.son("clic").jouer(p);
        if (etat.pret(c.indice)) {
            // il change son offre : plus personne n'est prêt, le compte à rebours ne peut pas partir pendant la saisie
            changement();
        }
        int numero = ++numeroSaisie;
        c.saisie = numero;
        c.fermetureAttendue = true;
        p.closeInventory();
        c.fermetureAttendue = false;
        demanderMontant(p, c, sorte, numero, null);
        // passé le délai, la saisie est abandonnée et le menu revient
        p.getScheduler().runDelayed(plugin, t -> delaiSaisie(p, c, numero), null, reglages.delaiSaisie * 20L);
    }

    private void demanderMontant(Player p, Cote c, String sorte, int numero, String erreur) {
        Textes t = plugin.textes();
        String autre = cotes[1 - c.indice].nom;
        boolean argent = sorte.equals("argent");
        String solde = argent ? Montants.nombre(plugin.economie() == null ? 0 : plugin.economie().getBalance(p))
                : Montants.nombre(Experience.total(p));
        String actuel = argent ? Montants.brut(c.argent) : String.valueOf(c.exp);
        String base = "saisie." + sorte;
        Saisie.Ecran ecran = new Saisie.Ecran(t.lignesBrutes(base + ".titre", "joueur", autre),
                t.lignesBrutes(base + ".corps", "joueur", autre, "solde", solde, "montant", actuel), erreur,
                t.brut(base + ".champ"), argent && c.argent.signum() == 0 || !argent && c.exp == 0 ? "" : actuel,
                t.brut("saisie.valider"), t.brut("saisie.annuler"),
                t.brut(base + ".chat", "joueur", autre, "solde", solde, "mot", t.brut("saisie.mot-annuler")));
        plugin.saisie().demander(p, sorte, ecran, (joueur, texte) -> montantRecu(joueur, c, sorte, numero, texte));
    }

    /** Réponse à la saisie, sur le fil du joueur. texte null : annulé. */
    private synchronized void montantRecu(Player p, Cote c, String sorte, int numero, String texte) {
        if (phase != Phase.OUVERT || c.saisie != numero) {
            // échange fini entre-temps (objets déjà rendus) ou saisie remplacée : on referme seulement le dialogue
            plugin.aveugle().close(p);
            return;
        }
        if (texte != null) {
            boolean argent = sorte.equals("argent");
            BigDecimal valeur = lireMontant(texte, argent);
            if (valeur == null) {
                demanderMontant(p, c, sorte, numero, plugin.textes().brut("saisie.illisible"));
                return;
            }
            if (argent) {
                Economy eco = plugin.economie();
                if (eco == null) {
                    plugin.aveugle().close(p);
                    rouvrir(p, c);
                    return;
                }
                if (valeur.signum() > 0 && !eco.has(p, valeur.doubleValue())) {
                    demanderMontant(p, c, sorte, numero, plugin.textes().brut("saisie.trop-argent",
                            "solde", Montants.nombre(eco.getBalance(p))));
                    return;
                }
                if (valeur.compareTo(c.argent) != 0) {
                    c.argent = valeur;
                    changement();
                }
            } else {
                long total = Experience.total(p);
                if (valeur.longValue() > total) {
                    demanderMontant(p, c, sorte, numero, plugin.textes().brut("saisie.trop-exp",
                            "solde", Montants.nombre(total)));
                    return;
                }
                if (valeur.longValue() != c.exp) {
                    c.exp = valeur.longValue();
                    changement();
                }
            }
        }
        rouvrir(p, c);
    }

    /** « 0 » retire l'offre ; sinon un montant positif (EXP : nombre entier de points). null s'il ne se lit pas. */
    static BigDecimal lireMontant(String texte, boolean argent) {
        String t = texte.trim();
        if (t.matches("0+([.,]0*)?")) {
            return BigDecimal.ZERO;
        }
        BigDecimal v = Montants.lire(t, BigDecimal.valueOf(argent ? 1_000_000_000_000L : Integer.MAX_VALUE));
        if (v == null) {
            return null;
        }
        if (!argent) {
            if (v.stripTrailingZeros().scale() > 0) {
                return null;
            }
            return v.setScale(0);
        }
        return v;
    }

    private void rouvrir(Player p, Cote c) {
        c.saisie = 0;
        if (phase == Phase.OUVERT && p.isOnline() && !afficher(p, c)) {
            annuler(Raison.MENU, null);
        }
    }

    private synchronized void delaiSaisie(Player p, Cote c, int numero) {
        if (phase != Phase.OUVERT || c.saisie != numero) {
            return;
        }
        plugin.saisie().oublier(p);
        plugin.textes().envoyer(p, "saisie.expiree");
        rouvrir(p, c);
    }

    // ------------------------------------------------------------------ fermeture du menu

    /**
     * Le menu de ce joueur vient de se fermer : vrai si ce n'est pas le plugin qui l'a fermé (saisie d'un montant, fin).
     * Le menu ne doit alors plus être refermé en rendant les objets.
     */
    synchronized boolean fermetureImprevue(Cote c) {
        if (phase != Phase.OUVERT || c.fermetureAttendue || c.saisie != 0) {
            return false;
        }
        c.menuFerme = true;
        return true;
    }

    /**
     * Un autre plugin a pris pour lui un clic du joueur dans son inventaire (l'objet des pages d'inventaire) : la page
     * portée a pu changer, le bouton des pages suit au tick suivant.
     */
    synchronized void clicTiers(Player p, Cote c) {
        if (phase != Phase.OUVERT) {
            return;
        }
        c.clicTiers = Bukkit.getCurrentTick();
        p.getScheduler().run(plugin, t -> {
            synchronized (this) {
                if (phase == Phase.OUVERT) {
                    c.menu.dessiner();
                }
            }
        }, null);
    }

    /**
     * Le menu vient d'être remplacé par un autre. Vrai si c'est la suite d'un clic que cet autre plugin a pris (la liste des
     * pages d'inventaire, par un maj-clic) : cet autre menu est refusé ({@link #ouvertureRefusee}) et celui de l'échange
     * revient au tick suivant, au lieu d'annuler un échange que personne n'a voulu quitter.
     */
    synchronized boolean remplace(Player p, Cote c) {
        if (phase != Phase.OUVERT || c.fermetureAttendue || c.saisie != 0
                || Bukkit.getCurrentTick() - (long) c.clicTiers > DELAI_CLIC_TIERS) {
            return false;
        }
        c.menuFerme = true;
        c.aRouvrir = true;
        p.getScheduler().run(plugin, t -> revenir(p, c), null);
        return true;
    }

    /** Ticks après un clic pris par un autre plugin pendant lesquels le menu qu'il ouvre est la suite de ce clic. */
    private static final int DELAI_CLIC_TIERS = 2;

    synchronized boolean ouvertureRefusee(Cote c, Inventory autre) {
        return phase == Phase.OUVERT && c.aRouvrir && autre.getHolder(false) != c.menu;
    }

    private synchronized void revenir(Player p, Cote c) {
        if (phase != Phase.OUVERT || !c.aRouvrir) {
            return;
        }
        c.aRouvrir = false;
        c.menuFerme = false;
        if (p.isOnline() && !afficher(p, c)) {
            annuler(Raison.MENU, null);
        }
    }

    /** Menu fermé par le joueur (Échap) ou par un autre plugin : l'échange est annulé. Fil du joueur. */
    void ferme(Cote c) {
        synchronized (this) {
            if (phase != Phase.OUVERT || c.saisie != 0) {
                return;
            }
        }
        annuler(Raison.FERME, c.id);
    }

    // ------------------------------------------------------------------ compte à rebours et fin

    private void lancerDecompte() {
        arreterTache();
        Player p = cotes[0].joueur();
        if (p == null) {
            return;
        }
        tache = p.getScheduler().runAtFixedRate(plugin, this::tic, null, reglages.intervalle, reglages.intervalle);
        for (Cote x : cotes) {
            reglages.son("decompte").jouer(x.joueur());
        }
    }

    private void arreterTache() {
        if (tache != null) {
            tache.cancel();
            tache = null;
        }
    }

    private synchronized void tic(ScheduledTask t) {
        if (t != tache || phase != Phase.OUVERT || !etat.decompte()) {
            t.cancel();
            return;
        }
        if (etat.seconde()) {
            arreterTache();
            finir();
            return;
        }
        for (Cote x : cotes) {
            reglages.son("decompte").jouer(x.joueur());
        }
        dessiner();
    }

    /** Le compte à rebours est fini : tout est revérifié, puis tout part ou rien. Fil principal. */
    private void finir() {
        Player[] p = {cotes[0].joueur(), cotes[1].joueur()};
        if (p[0] == null || p[1] == null || p[0].isDead() || p[1].isDead()) {
            // départ ou mort : son évènement annule l'échange de lui-même
            etat.offreChangee();
            dessiner();
            return;
        }
        for (Cote c : cotes) {
            // en saisie, ou menu fermé juste avant la fin (l'annulation suit au tick suivant) : rien ne part
            if (c.saisie != 0 || c.menuFerme) {
                etat.offreChangee();
                dessiner();
                return;
            }
        }
        long[] exp = {Experience.total(p[0]), Experience.total(p[1])};
        for (int i = 0; i < 2; i++) {
            if (cotes[i].exp > exp[i]) {
                echecFinal(i, "exp", p);
                return;
            }
        }
        long[] expApres = Experience.apres(exp[0], exp[1], cotes[0].exp, cotes[1].exp);
        for (int i = 0; i < 2; i++) {
            if (Experience.depasse(exp[i], expApres[i])) {
                echecFinal(i, "exp-max", p);
                return;
            }
        }
        if (cotes[0].argent.signum() > 0 || cotes[1].argent.signum() > 0) {
            Economy eco = plugin.economie();
            if (eco == null) {
                echecFinal(-1, "economie", p);
                return;
            }
            Transfert.Issue issue = Transfert.argent(new Transfert.Banque() {
                @Override
                public boolean solde(int cote, double montant) {
                    return eco.has(p[cote], montant);
                }

                @Override
                public boolean retirer(int cote, double montant) {
                    return eco.withdrawPlayer(p[cote], montant).transactionSuccess();
                }

                @Override
                public boolean deposer(int cote, double montant) {
                    return eco.depositPlayer(p[cote], montant).transactionSuccess();
                }
            }, cotes[0].argent.doubleValue(), cotes[1].argent.doubleValue(), e -> plugin.getLogger().log(Level.SEVERE,
                    "Erreur de l'économie pendant l'échange entre " + cotes[0].nom + " (donne " + cotes[0].argent.toPlainString()
                            + " SHCoins) et " + cotes[1].nom + " (donne " + cotes[1].argent.toPlainString() + ")", e));
            switch (issue) {
                case SOLDE_0 -> {
                    echecFinal(0, "argent", p);
                    return;
                }
                case SOLDE_1 -> {
                    echecFinal(1, "argent", p);
                    return;
                }
                case REFUS -> {
                    echecFinal(-1, "economie", p);
                    return;
                }
                default -> {
                    // FAIT
                }
            }
        }
        for (int i = 0; i < 2; i++) {
            // seul un côté dont l'EXP change est réécrit
            if (expApres[i] != exp[i]) {
                Experience.fixer(p[i], expApres[i]);
            }
        }
        phase = Phase.FINI;
        List<ItemStack> donne0 = cotes[0].offre.vider();
        List<ItemStack> donne1 = cotes[1].offre.vider();
        cotes[0].rendu = true;
        cotes[1].rendu = true;
        for (int i = 0; i < 2; i++) {
            fermerMenu(p[i], cotes[i]);
        }
        Dons.donner(p[1], donne0);
        Dons.donner(p[0], donne1);
        plugin.echanges().termine(this);
        plugin.echanges().rendu(cotes[0].id, this);
        plugin.echanges().rendu(cotes[1].id, this);
        // noté avant les messages : tout est déjà parti, l'échange reste dans le journal quoi qu'il arrive ensuite
        Journal.Ligne ligne = Journal.Ligne.fait(this, donne0, donne1);
        plugin.journal().noter(ligne);
        plugin.tracer(ligne);
        // l'argent est déjà écrit par l'économie, l'inventaire ne l'est sinon que toutes les quelques minutes : un serveur coupé
        // net rendrait l'objet à son ancien propriétaire, payé, ou le laisserait aux deux
        for (Player x : p) {
            x.saveData();
        }
        rapport(p[0], cotes[0], cotes[1], donne1, donne0);
        rapport(p[1], cotes[1], cotes[0], donne0, donne1);
        for (Player x : p) {
            reglages.son("fait").jouer(x);
        }
    }

    /** La vérification finale a échoué : rien n'a bougé, plus personne n'est prêt, les deux joueurs savent pourquoi. */
    private void echecFinal(int fautif, String quoi, Player[] p) {
        etat.offreChangee();
        for (int i = 0; i < 2; i++) {
            String cle = fautif < 0 ? "fin.echec." + quoi : "fin.echec." + quoi + (fautif == i ? ".soi" : ".autre");
            plugin.textes().envoyer(p[i], cle, "joueur", fautif < 0 ? cotes[1 - i].nom : cotes[fautif].nom);
            reglages.son("refus").jouer(p[i]);
        }
        dessiner();
    }

    private void rapport(Player p, Cote moi, Cote lui, List<ItemStack> recus, List<ItemStack> donnes) {
        Textes t = plugin.textes();
        t.envoyer(p, "fin.titre", "joueur", lui.nom);
        if (lui.argent.signum() > 0) {
            t.envoyer(p, "fin.recu-argent", "montant", Montants.nombre(lui.argent.doubleValue()));
        }
        if (lui.exp > 0) {
            t.envoyer(p, "fin.recu-exp", "montant", Montants.nombre(lui.exp));
        }
        for (ItemStack o : regrouper(recus)) {
            p.sendMessage(t.texte("fin.recu-objet", nomObjet(o), "quantite", o.getAmount()));
        }
        if (moi.argent.signum() > 0) {
            t.envoyer(p, "fin.donne-argent", "montant", Montants.nombre(moi.argent.doubleValue()));
        }
        if (moi.exp > 0) {
            t.envoyer(p, "fin.donne-exp", "montant", Montants.nombre(moi.exp));
        }
        for (ItemStack o : regrouper(donnes)) {
            p.sendMessage(t.texte("fin.donne-objet", nomObjet(o), "quantite", o.getAmount()));
        }
    }

    /** Quantité la plus grande qu'accepte l'infobulle d'un objet dans le chat. */
    static final int INFOBULLE_MAX = 99;

    /** Nom de l'objet dans sa couleur du jeu, avec son infobulle au survol. */
    static Component nomObjet(ItemStack o) {
        int quantite = quantiteInfobulle(o.getAmount());
        ItemStack survol = quantite == o.getAmount() ? o : o.asQuantity(quantite);
        return o.effectiveName().hoverEvent(survol.asHoverEvent());
    }

    /**
     * Quantité donnée à l'infobulle : le jeu ne la prend que de 1 à {@value #INFOBULLE_MAX}, et des piles réunies
     * dépassent (six piles de 64 font 384). La ligne du message garde la vraie quantité.
     */
    static int quantiteInfobulle(int quantite) {
        return Math.clamp(quantite, 1, INFOBULLE_MAX);
    }

    /** Les piles pareilles réunies (quantités additionnées, sans limite de pile) : une ligne par objet. */
    static List<ItemStack> regrouper(List<ItemStack> objets) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack o : objets) {
            ItemStack meme = null;
            for (ItemStack x : out) {
                if (x.isSimilar(o)) {
                    meme = x;
                    break;
                }
            }
            if (meme == null) {
                out.add(o.clone());
            } else {
                meme.setAmount(meme.getAmount() + o.getAmount());
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ annulation

    /**
     * Annule l'échange (une seule fois) et rend à chacun son offre. Sur le fil principal, les deux côtés sont rendus
     * tout de suite ; ailleurs, seul « surSonFil » (le joueur dont c'est le fil, ou null) l'est, l'autre côté passe par
     * l'ordonnanceur de son joueur.
     */
    void annuler(Raison raison, UUID cause) {
        annuler(raison, cause, null);
    }

    void annuler(Raison raison, UUID cause, UUID surSonFil) {
        synchronized (this) {
            if (phase != Phase.OUVERT) {
                return;
            }
            phase = Phase.ANNULE;
            arreterTache();
        }
        plugin.echanges().termine(this);
        for (Cote c : cotes) {
            Player p = c.joueur();
            if (p != null) {
                String qui = c.id.equals(cause) ? ".soi" : ".autre";
                String cle = "annule." + raison.cle + qui;
                if (raison == Raison.ARRET || raison == Raison.STAFF || raison == Raison.MENU) {
                    cle = "annule." + raison.cle;
                }
                plugin.textes().envoyer(p, cle, "joueur", cotes[1 - c.indice].nom);
                reglages.son("annule").jouer(p);
            }
        }
        plugin.journal().noter(Journal.Ligne.annule(this, raison));
        boolean principal = plugin.principal();
        for (Cote c : cotes) {
            if (principal || c.id.equals(surSonFil)) {
                rendre(c);
            } else {
                Player p = c.joueur();
                if (p != null) {
                    p.getScheduler().run(plugin, t -> rendre(c), null);
                }
            }
        }
    }

    /**
     * Rend son offre au joueur de ce côté, une seule fois, et ferme son menu et sa saisie. À appeler sur son fil. Mort,
     * il les reçoit à sa réapparition ; parti, rien ne se passe ici (son départ les lui rend).
     */
    void rendre(Cote c) {
        Player p = c.joueur();
        if (p == null) {
            return;
        }
        if (p.isDead() && plugin.isEnabled() && !plugin.arret()) {
            p.getScheduler().runDelayed(plugin, t -> rendre(c), null, 10L);
            return;
        }
        List<ItemStack> objets;
        synchronized (this) {
            if (c.rendu) {
                return;
            }
            c.rendu = true;
            objets = c.offre.vider();
            c.saisie = 0;
        }
        plugin.saisie().oublier(p);
        fermerMenu(p, c);
        if (!objets.isEmpty()) {
            Dons.donner(p, objets);
        }
        plugin.echanges().rendu(c.id, this);
    }

    private void fermerMenu(Player p, Cote c) {
        if (c.menu != null && !c.menuFerme && p.getOpenInventory().getTopInventory().getHolder() == c.menu) {
            c.fermetureAttendue = true;
            p.closeInventory();
            c.fermetureAttendue = false;
        }
    }

    /** Le joueur de ce côté part : son offre lui est rendue tout de suite, sur son fil, avant l'enregistrement de son inventaire. */
    void depart(Player p) {
        Cote c = coteDe(p.getUniqueId());
        if (c == null) {
            return;
        }
        annuler(Raison.DECONNEXION, p.getUniqueId(), p.getUniqueId());
        List<ItemStack> objets;
        synchronized (this) {
            if (c.rendu) {
                plugin.echanges().rendu(c.id, this);
                return;
            }
            c.rendu = true;
            objets = c.offre.vider();
        }
        if (!objets.isEmpty()) {
            Dons.donner(p, objets);
        }
        plugin.echanges().rendu(c.id, this);
    }
}
