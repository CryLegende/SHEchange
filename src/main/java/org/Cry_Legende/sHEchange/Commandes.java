package org.Cry_Legende.sHEchange;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * /echange (joueurs) et /shechange (staff, console comprise).
 */
final class Commandes implements TabExecutor {

    private static final Set<String> ACCEPTER = Set.of("accepter", "accept");
    private static final Set<String> REFUSER = Set.of("refuser", "deny");
    private static final Set<String> COUPER = Set.of("couper", "toggle");
    private static final Set<String> HISTORIQUE = Set.of("historique", "history");
    private static final List<String> ADMIN = List.of("log", "show", "cancel", "reload");

    private final SHEchange plugin;

    Commandes(SHEchange plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender s, @NotNull Command cmd, @NotNull String label, String @NotNull [] a) {
        if (cmd.getName().equalsIgnoreCase("shechange")) {
            admin(s, a);
        } else {
            joueur(s, a);
        }
        return true;
    }

    // ------------------------------------------------------------------ /echange

    private void joueur(CommandSender s, String[] a) {
        Textes t = plugin.textes();
        if (!(s instanceof Player p)) {
            t.envoyer(s, "admin.joueurs-seulement");
            return;
        }
        if (!p.hasPermission("shechange.use")) {
            t.envoyer(p, "refus.permission");
            return;
        }
        if (a.length == 0) {
            t.envoyer(p, "usage");
            t.envoyer(p, "historique.astuce");
            return;
        }
        String sous = a[0].toLowerCase(Locale.ROOT);
        String nom = a.length > 1 ? a[1] : null;
        Echanges e = plugin.echanges();
        if (ACCEPTER.contains(sous)) {
            e.accepter(p, nom);
        } else if (REFUSER.contains(sous)) {
            e.refuser(p, nom);
        } else if (COUPER.contains(sous)) {
            t.envoyer(p, e.couper(p) ? "couper.retabli" : "couper.coupe");
        } else if (HISTORIQUE.contains(sous)) {
            plugin.historique().ouvrir(p, 0);
        } else {
            e.demander(p, a[0]);
        }
    }

    // ------------------------------------------------------------------ /shechange

    private void admin(CommandSender s, String[] a) {
        Textes t = plugin.textes();
        String sous = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        if (!ADMIN.contains(sous) || !s.hasPermission("shechange.admin." + sous)) {
            List<String> permis = permises(s);
            if (permis.isEmpty()) {
                t.envoyer(s, "refus.permission");
            } else {
                t.envoyer(s, "admin.usage", "sous-commandes", String.join("|", permis));
            }
            return;
        }
        switch (sous) {
            case "reload" -> plugin.recharger(s);
            case "log" -> log(s, a);
            case "show" -> show(s, a);
            case "cancel" -> cancel(s, a);
            default -> {
            }
        }
    }

    private List<String> permises(CommandSender s) {
        List<String> out = new ArrayList<>();
        for (String c : ADMIN) {
            if (s.hasPermission("shechange.admin." + c)) {
                out.add(c);
            }
        }
        return out;
    }

    /** UUID d'un joueur d'après son pseudo : en ligne, connu du serveur, sinon celui que le serveur lui donnerait. */
    static UUID uuid(String nom) {
        Player p = Bukkit.getPlayerExact(nom);
        if (p != null) {
            return p.getUniqueId();
        }
        OfflinePlayer o = Bukkit.getOfflinePlayerIfCached(nom);
        if (o != null) {
            return o.getUniqueId();
        }
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + nom).getBytes(StandardCharsets.UTF_8));
    }

    private void log(CommandSender s, String[] a) {
        Textes t = plugin.textes();
        if (a.length < 2) {
            t.envoyer(s, "admin.log.usage");
            return;
        }
        String nom = a[1];
        int page;
        try {
            page = a.length > 2 ? Math.max(1, Integer.parseInt(a[2])) : 1;
        } catch (NumberFormatException e) {
            t.envoyer(s, "admin.log.usage");
            return;
        }
        UUID id = uuid(nom);
        int parPage = plugin.reglages().lignesParPage;
        String format = plugin.reglages().formatDate;
        plugin.journal().historique(id, page, parPage, pg -> plugin.surFilPrincipal(() -> {
            if (pg.total() == 0) {
                t.envoyer(s, "admin.log.vide", "joueur", nom);
                return;
            }
            int pages = Math.max(1, (pg.total() + parPage - 1) / parPage);
            t.envoyer(s, "admin.log.titre", "joueur", nom, "page", Math.min(page, pages), "pages", pages,
                    "total", pg.total());
            SimpleDateFormat df = new SimpleDateFormat(format, Locale.FRANCE);
            for (Journal.Ligne l : pg.lignes()) {
                boolean premier = id.equals(l.joueur1());
                String autre = premier ? l.nom2() : l.nom1();
                Component issue = l.fait() ? t.texte("admin.log.fait")
                        : t.texte("admin.log.annule", "raison", raison(l.raison()));
                Component ligne = t.texte("admin.log.ligne", "issue", issue, "date", df.format(new Date(l.debut())),
                        "id", l.id(), "autre", autre);
                Component survol = Component.empty();
                survol = survol.append(survolCote(l.nom1(), l.argent1(), l.exp1(), l.resume1(), l.fait()))
                        .append(Component.newline())
                        .append(survolCote(l.nom2(), l.argent2(), l.exp2(), l.resume2(), l.fait()))
                        .append(Component.newline()).append(t.texte("admin.log.survol-clic"));
                s.sendMessage(ligne.hoverEvent(HoverEvent.showText(survol))
                        .clickEvent(ClickEvent.runCommand("/shechange show " + l.id())));
            }
            Component nav = Component.empty();
            boolean avant = page > 1;
            boolean apres = page < pages;
            if (avant) {
                nav = nav.append(t.texte("admin.log.precedente").clickEvent(ClickEvent.runCommand(
                        "/shechange log " + nom + " " + (page - 1))));
            }
            if (avant && apres) {
                nav = nav.append(t.texte("admin.log.separateur"));
            }
            if (apres) {
                nav = nav.append(t.texte("admin.log.suivante").clickEvent(ClickEvent.runCommand(
                        "/shechange log " + nom + " " + (page + 1))));
            }
            if (avant || apres) {
                s.sendMessage(nav);
            }
        }), () -> plugin.surFilPrincipal(() -> t.envoyer(s, "admin.base-injoignable")));
    }

    private Component survolCote(String nom, BigDecimal argent, long exp, String resume, boolean fait) {
        Textes t = plugin.textes();
        Component c = t.texte("admin.log.survol-titre", "joueur", nom);
        boolean rien = true;
        if (argent != null && argent.signum() > 0) {
            c = c.append(Component.newline()).append(t.texte("admin.log.survol-argent", "montant", Montants.nombre(argent.doubleValue())));
            rien = false;
        }
        if (exp > 0) {
            c = c.append(Component.newline()).append(t.texte("admin.log.survol-exp", "montant", Montants.nombre(exp)));
            rien = false;
        }
        if (resume != null && !resume.isBlank()) {
            c = c.append(Component.newline()).append(t.texte("admin.log.survol-objets", "objets", Component.text(resume)));
            rien = false;
        }
        if (rien) {
            c = c.append(Component.newline()).append(t.texte(fait ? "admin.log.survol-rien" : "admin.log.survol-offre-rendue"));
        }
        return c;
    }

    private String raison(String cle) {
        String k = cle == null || cle.isBlank() ? "inconnue" : cle;
        return plugin.textes().brut("raisons." + k);
    }

    private void show(CommandSender s, String[] a) {
        Textes t = plugin.textes();
        long id;
        try {
            id = Long.parseLong(a.length > 1 ? a[1].replace("#", "") : "");
        } catch (NumberFormatException e) {
            t.envoyer(s, "admin.show.usage");
            return;
        }
        String format = plugin.reglages().formatDate;
        plugin.journal().detail(id, l -> plugin.surFilPrincipal(() -> {
            if (l == null) {
                t.envoyer(s, "admin.show.introuvable", "id", id);
                return;
            }
            SimpleDateFormat df = new SimpleDateFormat(format, Locale.FRANCE);
            t.envoyer(s, "admin.show.titre", "id", l.id(), "date", df.format(new Date(l.debut())));
            t.envoyer(s, "admin.show.joueurs", "joueur1", l.nom1(), "joueur2", l.nom2());
            if (!l.fait()) {
                t.envoyer(s, "admin.show.annule", "raison", raison(l.raison()));
                return;
            }
            t.envoyer(s, "admin.show.fait", "duree", (Math.max(0, l.fin() - l.debut()) + 500) / 1000);
            cote(s, l.nom1(), l.argent1(), l.exp1(), l.objets1(), l.resume1());
            cote(s, l.nom2(), l.argent2(), l.exp2(), l.objets2(), l.resume2());
        }), () -> plugin.surFilPrincipal(() -> t.envoyer(s, "admin.base-injoignable")));
    }

    private void cote(CommandSender s, String nom, BigDecimal argent, long exp, byte[] objets, String resume) {
        Textes t = plugin.textes();
        t.envoyer(s, "admin.show.a-donne", "joueur", nom);
        boolean rien = true;
        if (argent != null && argent.signum() > 0) {
            t.envoyer(s, "admin.show.argent", "montant", Montants.nombre(argent.doubleValue()));
            rien = false;
        }
        if (exp > 0) {
            t.envoyer(s, "admin.show.exp", "montant", Montants.nombre(exp));
            rien = false;
        }
        List<ItemStack> lus = null;
        if (objets != null) {
            try {
                lus = List.of(ItemStack.deserializeItemsFromBytes(objets));
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Objets d'un échange illisibles : " + e.getMessage());
            }
        }
        if (lus != null && !lus.isEmpty()) {
            for (ItemStack o : Echange.regrouper(lus)) {
                s.sendMessage(t.texte("admin.show.objet", Echange.nomObjet(o), "quantite", o.getAmount()));
            }
            rien = false;
        } else if (resume != null && !resume.isBlank()) {
            for (String partie : resume.split(", ")) {
                s.sendMessage(t.texte("admin.show.objet-texte", "texte", Component.text(partie)));
            }
            rien = false;
        }
        if (rien) {
            t.envoyer(s, "admin.show.rien");
        }
    }

    private void cancel(CommandSender s, String[] a) {
        Textes t = plugin.textes();
        if (a.length < 2) {
            t.envoyer(s, "admin.cancel.usage");
            return;
        }
        Player p = Bukkit.getPlayerExact(a[1]);
        Echange e = p == null ? null : plugin.echanges().de(p.getUniqueId());
        if (e == null) {
            t.envoyer(s, "admin.cancel.aucun", "joueur", a[1]);
            return;
        }
        Echange.Cote c = e.coteDe(p.getUniqueId());
        e.annuler(Echange.Raison.STAFF, null);
        t.envoyer(s, "admin.cancel.fait", "joueur", p.getName(), "autre", e.cote(1 - c.indice).nom);
    }

    // ------------------------------------------------------------------ complétion

    @Override
    public List<String> onTabComplete(@NotNull CommandSender s, @NotNull Command cmd, @NotNull String label, String @NotNull [] a) {
        List<String> out = new ArrayList<>();
        if (cmd.getName().equalsIgnoreCase("shechange")) {
            if (a.length == 1) {
                filtrer(permises(s), a[0], out);
            } else if (a.length == 2 && (a[0].equalsIgnoreCase("log") || a[0].equalsIgnoreCase("cancel"))
                    && s.hasPermission("shechange.admin." + a[0].toLowerCase(Locale.ROOT))) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (!(s instanceof Player v) || v.canSee(p)) {
                        filtrer(List.of(p.getName()), a[1], out);
                    }
                }
            }
            return out;
        }
        if (!(s instanceof Player moi) || !moi.hasPermission("shechange.use")) {
            return out;
        }
        if (a.length == 1) {
            filtrer(List.of("accepter", "refuser", "couper", "historique"), a[0], out);
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p != moi && moi.canSee(p) && !Echanges.cache(p)) {
                    filtrer(List.of(p.getName()), a[0], out);
                }
            }
        } else if (a.length == 2 && (ACCEPTER.contains(a[0].toLowerCase(Locale.ROOT))
                || REFUSER.contains(a[0].toLowerCase(Locale.ROOT)))) {
            filtrer(plugin.echanges().demandeurs(moi), a[1], out);
        }
        return out;
    }

    private static void filtrer(List<String> choix, String debut, List<String> out) {
        String d = debut.toLowerCase(Locale.ROOT);
        for (String c : choix) {
            if (c.toLowerCase(Locale.ROOT).startsWith(d)) {
                out.add(c);
            }
        }
    }
}
