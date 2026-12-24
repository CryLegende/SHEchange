package org.Cry_Legende.sHEchange;

import net.milkbowl.vault.economy.Economy;
import org.Cry_Legende.socle.DialogBlindness;
import org.Cry_Legende.socle.FichierConfig;
import org.Cry_Legende.socle.Socle;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.Objects;
import java.util.logging.Level;

/**
 * Échanges entre deux joueurs : objets, SHCoins et EXP dans un menu commun, avec compte à rebours.
 */
public final class SHEchange extends JavaPlugin {

    private volatile Reglages reglages;
    private volatile Textes textes;
    private YamlConfiguration config;
    private Echanges echanges;
    private Journal journal;
    private Saisie saisie;
    private DialogBlindness aveugle;
    private Historique historique;
    private Pages pages = Pages.AUCUNE;
    private Runnable retirerVariables = () -> {
    };
    private volatile Economy economie;
    private Thread principal;
    private volatile boolean arret;

    @Override
    public void onEnable() {
        principal = Thread.currentThread();
        Socle.demarrer(this);
        PluginManager pm = getServer().getPluginManager();
        try {
            config = FichierConfig.charger(this, "config.yml");
            reglages = new Reglages(config, getLogger());
            textes = new Textes(FichierConfig.charger(this, "messages.yml"));
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException e) {
            getLogger().log(Level.SEVERE, "Configuration illisible, SHEchange ne démarre pas : " + e.getMessage());
            pm.disablePlugin(this);
            return;
        }
        journal = new Journal(section(config, "base-de-donnees"), getLogger());
        journal.preparer();
        economie = chercherEconomie();
        echanges = new Echanges(this);
        aveugle = new DialogBlindness(this, reglages.aveugler);
        saisie = new Saisie(this);
        historique = new Historique(this);
        lierPages(pm);
        // aveugle s'inscrit lui-même
        pm.registerEvents(saisie, this);
        pm.registerEvents(historique, this);
        pm.registerEvents(new Ecouteurs(this), this);
        Commandes commandes = new Commandes(this);
        for (String nom : new String[]{"echange", "shechange"}) {
            PluginCommand c = Objects.requireNonNull(getCommand(nom));
            c.setExecutor(commandes);
            c.setTabCompleter(commandes);
        }
        if (pm.isPluginEnabled("PlaceholderAPI")) {
            retirerVariables = LienPlaceholders.ouvrir(this);
        }
        // l'économie peut s'enregistrer après ce plugin : vérifiée une fois tous les plugins démarrés
        getServer().getGlobalRegionScheduler().run(this, t -> {
            Economy e = economie();
            getLogger().info("Prêt. Argent " + (e == null ? "indisponible (pas d'économie Vault)" : "par " + e.getName()) + ".");
        });
    }

    @Override
    public void onDisable() {
        arret = true;
        retirerVariables.run();
        if (echanges != null) {
            echanges.arreterTout();
        }
        if (historique != null) {
            historique.fermerTout();
        }
        if (saisie != null) {
            saisie.vider();
        }
        if (aveugle != null) {
            aveugle.shutdown();
        }
        if (journal != null) {
            journal.fermer();
        }
    }

    /** Pages d'inventaire : la classe qui touche à SHInventoryPages n'est chargée que s'il est là. */
    private void lierPages(PluginManager pm) {
        if (!pm.isPluginEnabled("SHInventoryPages")) {
            return;
        }
        try {
            pages = LienPages.ouvrir();
        } catch (RuntimeException | LinkageError e) {
            getLogger().warning("SHInventoryPages présent mais inutilisable, pas de bouton des pages : " + e);
        }
    }

    private Economy chercherEconomie() {
        if (!getServer().getPluginManager().isPluginEnabled("Vault")) {
            return null;
        }
        try {
            RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
            return rsp == null ? null : rsp.getProvider();
        } catch (NoClassDefFoundError e) {
            return null;
        }
    }

    /** /shechange reload : relit config.yml et messages.yml ; un fichier illisible ne change rien. */
    void recharger(CommandSender s) {
        YamlConfiguration nouvelle;
        Reglages r;
        Textes t;
        String fichier = "config.yml";
        try {
            nouvelle = FichierConfig.charger(this, "config.yml");
            r = new Reglages(nouvelle, getLogger());
            fichier = "messages.yml";
            t = new Textes(FichierConfig.charger(this, "messages.yml"));
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException e) {
            // la cause dit la ligne et le problème sans répéter le nom du fichier
            Throwable detail = e instanceof InvalidConfigurationException && e.getCause() != null ? e.getCause() : e;
            textes.envoyer(s, "admin.recharge-erreur", "fichier", fichier, "erreur", String.valueOf(detail.getMessage()));
            return;
        }
        boolean baseChangee = !Objects.equals(section(config, "base-de-donnees").getValues(true),
                section(nouvelle, "base-de-donnees").getValues(true));
        config = nouvelle;
        reglages = r;
        textes = t;
        aveugle.setEnabled(r.aveugler);
        Economy e = chercherEconomie();
        if (e != null) {
            economie = e;
        }
        textes.envoyer(s, "admin.recharge");
        if (baseChangee) {
            textes.envoyer(s, "admin.recharge-base");
        }
    }

    private static ConfigurationSection section(YamlConfiguration c, String nom) {
        ConfigurationSection s = c.getConfigurationSection(nom);
        return s != null ? s : c.createSection(nom);
    }

    /** Lance la commande « journal » de config.yml pour un échange fait (au tick suivant, par la console). */
    void tracer(Journal.Ligne l) {
        Textes t = textes;
        String rien = t.brut("journal.rien");
        String donne1 = Trace.donne(argent(t, l.argent1()), exp(t, l.exp1()), l.resume1(), rien);
        String donne2 = Trace.donne(argent(t, l.argent2()), exp(t, l.exp2()), l.resume2(), rien);
        String c = Trace.commande(reglages.journal, "joueur1", l.nom1(), "joueur2", l.nom2(), "donne1", donne1,
                "donne2", donne2, "duree", (Math.max(0, l.fin() - l.debut()) + 500) / 1000);
        if (c.isEmpty() || !isEnabled()) {
            return;
        }
        getServer().getGlobalRegionScheduler().run(this, tache -> {
            try {
                if (!getServer().dispatchCommand(getServer().getConsoleSender(), c)) {
                    getLogger().warning("Commande « journal » inconnue : " + c);
                }
            } catch (RuntimeException e) {
                getLogger().warning("Commande « journal » en erreur (" + e.getMessage() + ") : " + c);
            }
        });
    }

    private static String argent(Textes t, java.math.BigDecimal v) {
        return v == null || v.signum() <= 0 ? null : t.brut("journal.argent", "montant", Montants.nombre(v.doubleValue()));
    }

    private static String exp(Textes t, long v) {
        return v <= 0 ? null : t.brut("journal.exp", "montant", Montants.nombre(v));
    }

    // ------------------------------------------------------------------ fils

    /** Vrai sur le fil principal du serveur (jamais en même temps que les mondes). */
    boolean principal() {
        return Thread.currentThread() == principal;
    }

    /** Lance la tâche sur le fil de ce joueur : tout de suite si on y est déjà, sinon au prochain tick. */
    void surFilDe(Player p, Runnable r) {
        if (principal()) {
            r.run();
        } else if (isEnabled()) {
            p.getScheduler().run(this, t -> r.run(), null);
        }
    }

    /** Lance la tâche sur le fil principal (réponses de la base). */
    void surFilPrincipal(Runnable r) {
        if (principal()) {
            r.run();
        } else if (isEnabled()) {
            getServer().getGlobalRegionScheduler().execute(this, r);
        }
    }

    boolean arret() {
        return arret;
    }

    // ------------------------------------------------------------------ accès

    Reglages reglages() {
        return reglages;
    }

    Textes textes() {
        return textes;
    }

    Echanges echanges() {
        return echanges;
    }

    Journal journal() {
        return journal;
    }

    Saisie saisie() {
        return saisie;
    }

    DialogBlindness aveugle() {
        return aveugle;
    }

    Historique historique() {
        return historique;
    }

    Pages pages() {
        return pages;
    }

    /** L'économie de Vault (SHCoins), ou null sans Vault ni économie. */
    Economy economie() {
        Economy e = economie;
        if (e == null && reglages != null && reglages.argent) {
            e = chercherEconomie();
            economie = e;
        }
        return e;
    }
}
