package org.Cry_Legende.sHEchange;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Le journal des échanges dans MariaDB : une ligne par échange, fait ou annulé. Toutes les requêtes passent par un seul
 * fil, dans l'ordre où elles sont demandées ; le jeu n'attend jamais la base. Une écriture refusée est recopiée dans la
 * console pour que rien ne se perde.
 */
final class Journal {

    private static final Pattern NOM_TABLE = Pattern.compile("[A-Za-z0-9_]{1,64}");

    /** Une ligne du journal. Côté 1 : celui qui a fait la demande, côté 2 : celui qui l'a acceptée. */
    record Ligne(long id, long debut, long fin, String issue, String raison, UUID joueur1, String nom1, UUID joueur2,
                 String nom2, BigDecimal argent1, BigDecimal argent2, long exp1, long exp2, byte[] objets1,
                 byte[] objets2, String resume1, String resume2) {

        static Ligne fait(Echange e, List<ItemStack> donne1, List<ItemStack> donne2) {
            Echange.Cote a = e.cote(0);
            Echange.Cote b = e.cote(1);
            return new Ligne(0, e.debut, System.currentTimeMillis(), "fait", null, a.id, a.nom, b.id, b.nom, a.argent,
                    b.argent, a.exp, b.exp, octets(donne1), octets(donne2), resume(donne1), resume(donne2));
        }

        static Ligne annule(Echange e, Echange.Raison raison) {
            Echange.Cote a = e.cote(0);
            Echange.Cote b = e.cote(1);
            // rien n'a bougé : chacun a récupéré son offre, elle n'est pas notée
            return new Ligne(0, e.debut, System.currentTimeMillis(), "annule", raison.cle, a.id, a.nom, b.id, b.nom,
                    BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, null, null, null, null);
        }

        boolean fait() {
            return "fait".equals(issue);
        }
    }

    /** Une page de l'historique d'un joueur. */
    record Page(List<Ligne> lignes, int total) {
    }

    private final HikariDataSource source;
    private final String table;
    private final Logger log;
    private final ExecutorService fil = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "SHEchange-journal");
        t.setDaemon(true);
        return t;
    });

    Journal(ConfigurationSection c, Logger log) {
        this.log = log;
        String nom = c.getString("table", "shechange_echanges");
        if (!NOM_TABLE.matcher(nom).matches()) {
            throw new IllegalArgumentException("base-de-donnees.table : lettres, chiffres et _ seulement (" + nom + ")");
        }
        this.table = nom;
        HikariConfig h = new HikariConfig();
        h.setDriverClassName("org.mariadb.jdbc.Driver");
        h.setJdbcUrl("jdbc:mariadb://" + c.getString("hote", "localhost") + ":" + c.getInt("port", 3306) + "/"
                + c.getString("base", "skyhand"));
        h.setUsername(c.getString("utilisateur", "shechange"));
        h.setPassword(c.getString("mot-de-passe", ""));
        h.setMaximumPoolSize(Math.max(1, c.getInt("connexions", 2)));
        h.setMinimumIdle(1);
        h.setPoolName("SHEchange");
        h.setConnectionTimeout(5000);
        h.setMaxLifetime(1_800_000);
        h.setKeepaliveTime(60_000);
        // la base peut être injoignable au démarrage : le plugin démarre quand même, les écritures le diront
        h.setInitializationFailTimeout(-1);
        this.source = new HikariDataSource(h);
    }

    /** Crée la table si elle manque (sur le fil du journal, avant toute écriture). */
    void preparer() {
        executer("création de la table", () -> {
            try (Connection c = source.getConnection(); Statement s = c.createStatement()) {
                s.executeUpdate("CREATE TABLE IF NOT EXISTS `" + table + "` ("
                        + "`id` BIGINT NOT NULL AUTO_INCREMENT, "
                        + "`debut` BIGINT NOT NULL, "
                        + "`fin` BIGINT NOT NULL, "
                        + "`issue` VARCHAR(16) NOT NULL, "
                        + "`raison` VARCHAR(32) NULL, "
                        + "`joueur1` CHAR(36) NOT NULL, "
                        + "`nom1` VARCHAR(16) NOT NULL, "
                        + "`joueur2` CHAR(36) NOT NULL, "
                        + "`nom2` VARCHAR(16) NOT NULL, "
                        + "`argent1` DECIMAL(20,2) NOT NULL DEFAULT 0, "
                        + "`argent2` DECIMAL(20,2) NOT NULL DEFAULT 0, "
                        + "`exp1` BIGINT NOT NULL DEFAULT 0, "
                        + "`exp2` BIGINT NOT NULL DEFAULT 0, "
                        + "`objets1` MEDIUMBLOB NULL, "
                        + "`objets2` MEDIUMBLOB NULL, "
                        + "`resume1` TEXT NULL, "
                        + "`resume2` TEXT NULL, "
                        + "PRIMARY KEY (`id`), "
                        + "KEY `joueur1` (`joueur1`, `debut`), "
                        + "KEY `joueur2` (`joueur2`, `debut`), "
                        + "KEY `debut` (`debut`)"
                        + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
            }
        });
    }

    void noter(Ligne l) {
        executer("échange " + l.nom1() + " / " + l.nom2() + " (" + l.issue() + ")", () -> {
            try (Connection c = source.getConnection(); PreparedStatement ps = c.prepareStatement("INSERT INTO `" + table
                    + "` (`debut`, `fin`, `issue`, `raison`, `joueur1`, `nom1`, `joueur2`, `nom2`, `argent1`, `argent2`, "
                    + "`exp1`, `exp2`, `objets1`, `objets2`, `resume1`, `resume2`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setLong(1, l.debut());
                ps.setLong(2, l.fin());
                ps.setString(3, l.issue());
                ps.setString(4, l.raison());
                ps.setString(5, l.joueur1().toString());
                ps.setString(6, l.nom1());
                ps.setString(7, l.joueur2().toString());
                ps.setString(8, l.nom2());
                ps.setBigDecimal(9, l.argent1());
                ps.setBigDecimal(10, l.argent2());
                ps.setLong(11, l.exp1());
                ps.setLong(12, l.exp2());
                octets(ps, 13, l.objets1());
                octets(ps, 14, l.objets2());
                ps.setString(15, l.resume1());
                ps.setString(16, l.resume2());
                ps.executeUpdate();
            } catch (SQLException e) {
                log.warning("Échange non noté en base, le voici : " + l.nom1() + " a donné " + texte(l.argent1(), l.exp1(),
                        l.resume1()) + " ; " + l.nom2() + " a donné " + texte(l.argent2(), l.exp2(), l.resume2())
                        + " (" + l.issue() + (l.raison() == null ? "" : ", " + l.raison()) + ")");
                throw e;
            }
        });
    }

    /** Une page de l'historique du joueur, du plus récent au plus ancien ; « suite » est appelée sur le fil du journal. */
    void historique(UUID joueur, int page, int parPage, Consumer<Page> suite, Runnable erreur) {
        fil.execute(() -> {
            try (Connection c = source.getConnection()) {
                int total;
                try (PreparedStatement ps = c.prepareStatement("SELECT (SELECT COUNT(*) FROM `" + table
                        + "` WHERE `joueur1` = ?) + (SELECT COUNT(*) FROM `" + table + "` WHERE `joueur2` = ? AND `joueur1` <> ?)")) {
                    ps.setString(1, joueur.toString());
                    ps.setString(2, joueur.toString());
                    ps.setString(3, joueur.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        total = rs.getInt(1);
                    }
                }
                List<Ligne> lignes = new ArrayList<>();
                try (PreparedStatement ps = c.prepareStatement("SELECT * FROM (SELECT `id`, `debut`, `fin`, `issue`, `raison`, "
                        + "`joueur1`, `nom1`, `joueur2`, `nom2`, `argent1`, `argent2`, `exp1`, `exp2`, `resume1`, `resume2` FROM `"
                        + table + "` WHERE `joueur1` = ? UNION ALL SELECT `id`, `debut`, `fin`, `issue`, `raison`, `joueur1`, "
                        + "`nom1`, `joueur2`, `nom2`, `argent1`, `argent2`, `exp1`, `exp2`, `resume1`, `resume2` FROM `" + table
                        + "` WHERE `joueur2` = ? AND `joueur1` <> ?) t ORDER BY `debut` DESC, `id` DESC LIMIT ? OFFSET ?")) {
                    ps.setString(1, joueur.toString());
                    ps.setString(2, joueur.toString());
                    ps.setString(3, joueur.toString());
                    ps.setInt(4, parPage);
                    ps.setInt(5, Math.max(0, (page - 1) * parPage));
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            lignes.add(lire(rs, false));
                        }
                    }
                }
                suite.accept(new Page(lignes, total));
            } catch (SQLException | RuntimeException e) {
                log.log(Level.WARNING, "Lecture de l'historique de " + joueur + " impossible : " + e.getMessage());
                erreur.run();
            }
        });
    }

    /**
     * Les échanges faits (jamais les annulés) de ce joueur depuis « depuis », du plus récent au plus ancien, « max » au
     * plus, sans leurs objets ; « suite » est appelée sur le fil du journal.
     */
    void derniers(UUID joueur, long depuis, int max, Consumer<List<Ligne>> suite, Runnable erreur) {
        String colonnes = "`id`, `debut`, `fin`, `issue`, `raison`, `joueur1`, `nom1`, `joueur2`, `nom2`, `argent1`, `argent2`, "
                + "`exp1`, `exp2`, `resume1`, `resume2`";
        String fin = " AND `debut` >= ? AND `issue` = 'fait' ORDER BY `debut` DESC LIMIT ?";
        fil.execute(() -> {
            try (Connection c = source.getConnection();
                 PreparedStatement ps = c.prepareStatement("SELECT * FROM ((SELECT " + colonnes + " FROM `" + table
                         + "` WHERE `joueur1` = ?" + fin + ") UNION ALL (SELECT " + colonnes + " FROM `" + table
                         + "` WHERE `joueur2` = ? AND `joueur1` <> ?" + fin + ")) t ORDER BY `debut` DESC, `id` DESC LIMIT ?")) {
                String id = joueur.toString();
                ps.setString(1, id);
                ps.setLong(2, depuis);
                ps.setInt(3, max);
                ps.setString(4, id);
                ps.setString(5, id);
                ps.setLong(6, depuis);
                ps.setInt(7, max);
                ps.setInt(8, max);
                List<Ligne> lignes = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        lignes.add(lire(rs, false));
                    }
                }
                suite.accept(lignes);
            } catch (SQLException | RuntimeException e) {
                log.log(Level.WARNING, "Lecture des derniers échanges de " + joueur + " impossible : " + e.getMessage());
                erreur.run();
            }
        });
    }

    /** Un échange complet (objets compris) ; « suite » reçoit null s'il n'existe pas. Sur le fil du journal. */
    void detail(long id, Consumer<Ligne> suite, Runnable erreur) {
        fil.execute(() -> {
            try (Connection c = source.getConnection();
                 PreparedStatement ps = c.prepareStatement("SELECT * FROM `" + table + "` WHERE `id` = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    suite.accept(rs.next() ? lire(rs, true) : null);
                }
            } catch (SQLException | RuntimeException e) {
                log.log(Level.WARNING, "Lecture de l'échange n°" + id + " impossible : " + e.getMessage());
                erreur.run();
            }
        });
    }

    /** Attend la fin des écritures en cours (10 s au plus) puis ferme la base. */
    void fermer() {
        fil.shutdown();
        try {
            if (!fil.awaitTermination(10, TimeUnit.SECONDS)) {
                log.warning("Des écritures du journal n'ont pas pu finir avant l'arrêt.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        source.close();
    }

    private interface Travail {
        void faire() throws SQLException;
    }

    private void executer(String quoi, Travail t) {
        try {
            fil.execute(() -> {
                try {
                    t.faire();
                } catch (SQLException | RuntimeException e) {
                    log.log(Level.WARNING, "Journal des échanges, " + quoi + " : " + e.getMessage());
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            log.warning("Journal des échanges fermé, " + quoi + " non noté.");
        }
    }

    private static Ligne lire(ResultSet rs, boolean objets) throws SQLException {
        return new Ligne(rs.getLong("id"), rs.getLong("debut"), rs.getLong("fin"), rs.getString("issue"),
                rs.getString("raison"), uuid(rs.getString("joueur1")), rs.getString("nom1"), uuid(rs.getString("joueur2")),
                rs.getString("nom2"), rs.getBigDecimal("argent1"), rs.getBigDecimal("argent2"), rs.getLong("exp1"),
                rs.getLong("exp2"), objets ? rs.getBytes("objets1") : null, objets ? rs.getBytes("objets2") : null,
                rs.getString("resume1"), rs.getString("resume2"));
    }

    private static UUID uuid(String s) {
        try {
            return s == null ? null : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void octets(PreparedStatement ps, int i, byte[] b) throws SQLException {
        if (b == null) {
            ps.setNull(i, Types.BLOB);
        } else {
            ps.setBytes(i, b);
        }
    }

    private static byte[] octets(List<ItemStack> objets) {
        return objets.isEmpty() ? null : ItemStack.serializeItemsAsBytes(objets);
    }

    /** « 32x OAK_LOG, 1x BOOK (Main Dorée III) » : matière et nom donné à l'objet, lisibles sans le jeu. */
    static String resume(List<ItemStack> objets) {
        if (objets.isEmpty()) {
            return null;
        }
        List<String> parties = new ArrayList<>();
        for (ItemStack o : Echange.regrouper(objets)) {
            String nom = null;
            ItemMeta meta = o.getItemMeta();
            if (meta != null) {
                Component c = meta.hasDisplayName() ? meta.displayName() : meta.hasItemName() ? meta.itemName() : null;
                if (c != null) {
                    nom = PlainTextComponentSerializer.plainText().serialize(c);
                }
            }
            parties.add(o.getAmount() + "x " + o.getType().name().toUpperCase(Locale.ROOT)
                    + (nom == null || nom.isBlank() ? "" : " (" + nom + ")"));
        }
        return String.join(", ", parties);
    }

    private static String texte(BigDecimal argent, long exp, String resume) {
        List<String> p = new ArrayList<>();
        if (argent != null && argent.signum() > 0) {
            p.add(argent.toPlainString() + " SHCoins");
        }
        if (exp > 0) {
            p.add(exp + " EXP");
        }
        if (resume != null) {
            p.add(resume);
        }
        return p.isEmpty() ? "rien" : String.join(", ", p);
    }
}
