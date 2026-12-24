package org.Cry_Legende.sHEchange;

import org.Cry_Legende.socle.NomsJeu;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Les réglages de config.yml, lus une fois. Un échange garde les réglages de son début jusqu'à sa fin : un
 * rechargement ne change jamais le menu d'un échange ouvert.
 */
final class Reglages {

    static final int TAILLE_MENU = 54;
    private static final String FORMAT_DATE = "dd/MM/yy HH:mm";

    /** Un son de la charte : null = aucun son. */
    record Son(Sound son, float volume, float hauteur) {
        void jouer(Player p) {
            if (son != null && p != null) {
                p.playSound(p, son, volume, hauteur);
            }
        }
    }

    record Statut(int caseMenu, Material pasPret, Material pret, Material decompte) {
    }

    record Bouton(int caseMenu, Material matiere) {
    }

    // regles
    final int distanceMax;
    final boolean memeMonde;
    final Set<String> mondesInterdits;
    final Set<GameMode> modes;
    final int expirationDemande;
    /** Commandes de la console quand une demande arrive ({joueur} la reçoit, {demandeur} la fait). */
    final java.util.List<String> demandeCommandes;
    final boolean annulerSiDegat;
    // offres
    final boolean argent;
    final boolean exp;
    // décompte
    final int repetitions;
    final int intervalle;
    // menu
    final int[] casesJoueur;
    final int[] casesPartenaire;
    final Statut statut;
    final Statut statutPartenaire;
    final Bouton annuler;
    final Bouton boutonArgent;
    final Bouton boutonExp;
    final Bouton argentPartenaire;
    final Bouton expPartenaire;
    /** Bouton des pages d'inventaire, null s'il n'a pas de place dans le menu. */
    final Bouton boutonPages;
    /** Commande lancée par le joueur, {page} = la page à porter. */
    final String commandePages;
    /** Un clic droit passe à la page suivante (sinon le clic gauche). */
    final boolean droitSuivante;
    final Material decor;
    /** Pour chaque case du menu : rôle de la case (voir {@link Clics.Zone}) et indice dans les cases d'objets. */
    final Clics.Zone[] zones = new Clics.Zone[TAILLE_MENU];
    final int[] indices = new int[TAILLE_MENU];
    // saisie
    final boolean dialogues;
    final int protocoleMin;
    final boolean aveugler;
    final int delaiSaisie;
    // sons
    final Map<String, Son> sons = new HashMap<>();
    // trace de chaque échange fait (commande de la console)
    final String journal;
    // historique du staff, puis celui que voient les joueurs
    final int lignesParPage;
    final String formatDate;
    final int joursHistorique;
    final int maximumHistorique;
    final int objetsNommes;

    Reglages(FileConfiguration c, Logger log) {
        ConfigurationSection r = section(c, "regles");
        distanceMax = Math.max(0, r.getInt("distance-max", 100));
        memeMonde = r.getBoolean("meme-monde", true);
        mondesInterdits = new HashSet<>();
        for (String m : r.getStringList("mondes-interdits")) {
            mondesInterdits.add(m.toLowerCase(Locale.ROOT));
        }
        modes = EnumSet.noneOf(GameMode.class);
        for (String m : r.getStringList("modes-de-jeu")) {
            try {
                modes.add(GameMode.valueOf(m.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                log.warning("config.yml, regles.modes-de-jeu : mode de jeu inconnu « " + m + " », ignoré.");
            }
        }
        if (modes.isEmpty()) {
            modes.add(GameMode.SURVIVAL);
        }
        expirationDemande = Math.max(5, r.getInt("expiration-demande", 60));
        demandeCommandes = java.util.List.copyOf(c.getStringList("demande-commandes"));
        annulerSiDegat = r.getBoolean("annuler-si-degat", true);

        argent = c.getBoolean("offres.argent", true);
        exp = c.getBoolean("offres.exp", true);

        repetitions = Math.max(1, c.getInt("decompte.repetitions", 4));
        intervalle = Math.max(1, c.getInt("decompte.intervalle", 20));

        casesJoueur = cases(c.getIntegerList("menu.cases-joueur"));
        casesPartenaire = cases(c.getIntegerList("menu.cases-partenaire"));
        if (casesJoueur.length == 0 || casesJoueur.length != casesPartenaire.length) {
            throw new IllegalArgumentException("config.yml, menu : cases-joueur et cases-partenaire doivent avoir le même "
                    + "nombre de cases (" + casesJoueur.length + " et " + casesPartenaire.length + ")");
        }
        statut = statut(c, "menu.boutons.statut", log);
        statutPartenaire = statut(c, "menu.boutons.statut-partenaire", log);
        annuler = bouton(c, "menu.boutons.annuler", log);
        boutonArgent = bouton(c, "menu.boutons.argent", log);
        boutonExp = bouton(c, "menu.boutons.exp", log);
        argentPartenaire = bouton(c, "menu.boutons.argent-partenaire", log);
        expPartenaire = bouton(c, "menu.boutons.exp-partenaire", log);
        Material d = NomsJeu.materiau(c.getString("menu.decor"), log, "config.yml, menu.decor");
        decor = d == null ? Material.BLACK_STAINED_GLASS_PANE : d;

        java.util.Arrays.fill(zones, Clics.Zone.DECOR);
        java.util.Arrays.fill(indices, -1);
        for (int i = 0; i < casesJoueur.length; i++) {
            placer(casesJoueur[i], Clics.Zone.MES_CASES, i);
            placer(casesPartenaire[i], Clics.Zone.SES_CASES, i);
        }
        for (int b : new int[]{statut.caseMenu(), statutPartenaire.caseMenu(), annuler.caseMenu(),
                boutonArgent.caseMenu(), boutonExp.caseMenu(), argentPartenaire.caseMenu(), expPartenaire.caseMenu()}) {
            placer(b, Clics.Zone.BOUTON, -1);
        }
        boutonPages = pages(c, log);
        commandePages = c.getString("menu.boutons.pages.commande", "pages {page}").strip();
        droitSuivante = !"gauche".equalsIgnoreCase(c.getString("menu.boutons.pages.clic-suivante", "droit").strip());

        dialogues = c.getBoolean("saisie.dialogues", true);
        protocoleMin = c.getInt("saisie.protocole-min", 771);
        aveugler = c.getBoolean("saisie.aveugler-pendant-dialogues", true);
        delaiSaisie = Math.max(10, c.getInt("saisie.delai", 120));

        ConfigurationSection s = c.getConfigurationSection("sons");
        if (s != null) {
            for (String cle : s.getKeys(false)) {
                ConfigurationSection e = s.getConfigurationSection(cle);
                if (e == null) {
                    continue;
                }
                String nom = e.getString("nom", "");
                Sound son = nom == null || nom.isBlank() || nom.equalsIgnoreCase("none") ? null
                        : NomsJeu.son(nom, log, "config.yml, sons." + cle + ".nom");
                sons.put(cle, new Son(son, (float) e.getDouble("volume", 1.0), (float) e.getDouble("hauteur", 1.0)));
            }
        }

        journal = c.getString("journal", "");
        lignesParPage = Math.max(1, Math.min(30, c.getInt("historique.lignes-par-page", 8)));
        formatDate = formatDate(c.getString("historique.format-date", FORMAT_DATE), log);
        joursHistorique = Math.max(1, c.getInt("historique.joueur.jours", 30));
        maximumHistorique = Math.max(1, Math.min(500, c.getInt("historique.joueur.maximum", 50)));
        objetsNommes = Math.max(1, Math.min(17, c.getInt("historique.joueur.objets-nommes", 4)));
    }

    /** Le motif de date s'il se lit (« jj/MM/aa » ne se lit pas), sinon celui d'usine. */
    static String formatDate(String motif, Logger log) {
        try {
            new SimpleDateFormat(motif, Locale.FRANCE);
            return motif;
        } catch (IllegalArgumentException e) {
            log.warning("config.yml, historique.format-date : « " + motif + " » ne se lit pas (dd jour, MM mois, yy année, HH heure, mm "
                    + "minutes), " + FORMAT_DATE + " le remplace.");
            return FORMAT_DATE;
        }
    }

    Son son(String cle) {
        Son s = sons.get(cle);
        return s == null ? new Son(null, 0, 0) : s;
    }

    /** Monde interdit pour les échanges. */
    boolean mondeInterdit(String monde) {
        return mondesInterdits.contains(monde.toLowerCase(Locale.ROOT));
    }

    private void placer(int caseMenu, Clics.Zone zone, int indice) {
        if (zones[caseMenu] != Clics.Zone.DECOR) {
            throw new IllegalArgumentException("config.yml, menu : la case " + caseMenu + " est utilisée deux fois");
        }
        zones[caseMenu] = zone;
        indices[caseMenu] = indice;
    }

    /** Le bouton des pages ne prend jamais la place d'un autre : une case déjà prise (ou absente) le retire du menu. */
    private Bouton pages(FileConfiguration c, Logger log) {
        String chemin = "menu.boutons.pages";
        int i = c.getInt(chemin + ".case", -1);
        if (i < 0) {
            return null;
        }
        if (i >= TAILLE_MENU || zones[i] != Clics.Zone.DECOR) {
            log.warning("config.yml, " + chemin + ".case : la case " + i + " est hors du menu ou déjà prise, bouton retiré.");
            return null;
        }
        placer(i, Clics.Zone.BOUTON, -1);
        return new Bouton(i, mat(c, chemin + ".matiere", Material.PAPER, log));
    }

    private static int[] cases(List<Integer> liste) {
        List<Integer> ok = new ArrayList<>();
        for (Integer i : liste) {
            if (i == null || i < 0 || i >= TAILLE_MENU) {
                throw new IllegalArgumentException("config.yml, menu : case " + i + " hors du menu (0 à 53)");
            }
            ok.add(i);
        }
        return ok.stream().mapToInt(Integer::intValue).toArray();
    }

    private static Statut statut(FileConfiguration c, String chemin, Logger log) {
        return new Statut(caseDe(c, chemin), mat(c, chemin + ".pas-pret", Material.RED_STAINED_GLASS_PANE, log),
                mat(c, chemin + ".pret", Material.LIME_STAINED_GLASS_PANE, log),
                mat(c, chemin + ".decompte", Material.LIME_STAINED_GLASS_PANE, log));
    }

    private static Bouton bouton(FileConfiguration c, String chemin, Logger log) {
        return new Bouton(caseDe(c, chemin), mat(c, chemin + ".matiere", Material.STONE, log));
    }

    private static int caseDe(FileConfiguration c, String chemin) {
        int i = c.getInt(chemin + ".case", -1);
        if (i < 0 || i >= TAILLE_MENU) {
            throw new IllegalArgumentException("config.yml, " + chemin + ".case : " + i + " hors du menu (0 à 53)");
        }
        return i;
    }

    private static Material mat(FileConfiguration c, String chemin, Material defaut, Logger log) {
        Material m = NomsJeu.materiau(c.getString(chemin), log, "config.yml, " + chemin);
        return m == null || !m.isItem() || m.isAir() ? defaut : m;
    }

    private static ConfigurationSection section(FileConfiguration c, String nom) {
        ConfigurationSection s = c.getConfigurationSection(nom);
        return s != null ? s : c.createSection(nom);
    }
}
