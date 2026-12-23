package org.Cry_Legende.sHEchange;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Le menu d'échange d'un joueur : ses cases à gauche, l'offre de l'autre à droite, les états, l'argent et l'EXP.
 * Ce n'est qu'une vue : les objets montrés sont des copies, les vrais sont dans l'offre de l'échange.
 */
final class Menu implements InventoryHolder {

    final Echange echange;
    final int cote;
    private final Inventory inventaire;
    private final Reglages r;
    /** Ce qui a servi à dessiner chaque case la dernière fois : une case dont rien n'a changé n'est pas refaite. */
    private final Object[] dessine = new Object[Reglages.TAILLE_MENU];

    Menu(Echange echange, int cote, Component titre) {
        this.echange = echange;
        this.cote = cote;
        this.r = echange.reglages;
        this.inventaire = Bukkit.createInventory(this, Reglages.TAILLE_MENU, titre);
        ItemStack decor = decor(r.decor);
        for (int i = 0; i < Reglages.TAILLE_MENU; i++) {
            if (r.zones[i] == Clics.Zone.DECOR) {
                inventaire.setItem(i, decor);
            }
        }
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventaire;
    }

    /** Remet tout le menu à jour depuis l'échange. Les cases inchangées ne repartent pas vers le client. */
    void dessiner() {
        Echange.Cote moi = echange.cote(cote);
        Echange.Cote lui = echange.cote(1 - cote);
        for (int i = 0; i < r.casesJoueur.length; i++) {
            // l'offre remplace l'objet d'une case qui change : même objet = case inchangée
            objet(r.casesJoueur[i], moi.offre.objet(i));
            objet(r.casesPartenaire[i], lui.offre.objet(i));
        }
        Textes t = echange.plugin.textes();
        Etat etat = echange.etat;
        int secondes = etat.reste();
        String nomLui = lui.nom;

        String cle = etat.decompte() ? "decompte" : etat.pret(cote) ? "pret" : "pas-pret";
        Material m = etat.decompte() ? r.statut.decompte() : etat.pret(cote) ? r.statut.pret() : r.statut.pasPret();
        icone(r.statut.caseMenu(), m, etat.decompte() ? secondes : 1, "menu.statut." + cle, nomLui, secondes, null);

        cle = etat.decompte() ? "decompte" : etat.pret(1 - cote) ? "pret" : "pas-pret";
        m = etat.decompte() ? r.statutPartenaire.decompte() : etat.pret(1 - cote) ? r.statutPartenaire.pret()
                : r.statutPartenaire.pasPret();
        icone(r.statutPartenaire.caseMenu(), m, etat.decompte() ? secondes : 1, "menu.statut-partenaire." + cle, nomLui,
                secondes, null);

        icone(r.annuler.caseMenu(), r.annuler.matiere(), 1, "menu.annuler", nomLui, 0, null);

        boolean argent = echange.argentPossible();
        bouton(r.boutonArgent, argent, "menu.argent", nomLui, Montants.nombre(moi.argent.doubleValue()));
        bouton(r.argentPartenaire, argent, "menu.argent-partenaire", nomLui, Montants.nombre(lui.argent.doubleValue()));
        bouton(r.boutonExp, r.exp, "menu.exp", nomLui, Montants.nombre(moi.exp));
        bouton(r.expPartenaire, r.exp, "menu.exp-partenaire", nomLui, Montants.nombre(lui.exp));
        pages(moi.joueur());
    }

    private void bouton(Reglages.Bouton b, boolean actif, String cle, String nomLui, String montant) {
        if (!actif) {
            retirer(b);
            return;
        }
        icone(b.caseMenu(), b.matiere(), 1, cle, nomLui, 0, montant);
    }

    /** Les pages d'inventaire du joueur : rien à montrer s'il n'en a qu'une, ou s'il ne peut pas en changer ici. */
    private void pages(Player p) {
        if (r.boutonPages == null) {
            return;
        }
        Pages pages = echange.plugin.pages();
        int nombre = p == null ? 0 : pages.nombre(p);
        int portee = nombre < 2 ? 0 : pages.portee(p);
        if (portee < 1) {
            retirer(r.boutonPages);
            return;
        }
        int caseMenu = r.boutonPages.caseMenu();
        String signature = "pages|" + portee + '|' + nombre;
        if (signature.equals(dessine[caseMenu])) {
            return;
        }
        dessine[caseMenu] = signature;
        Textes t = echange.plugin.textes();
        Object[] valeurs = {"page", portee, "pages", nombre, "clic-suivante", r.droitSuivante ? "droit" : "gauche",
                "clic-precedente", r.droitSuivante ? "gauche" : "droit"};
        // la quantité de l'icône est le numéro de la page portée, comme l'objet des pages dans l'inventaire
        inventaire.setItem(caseMenu, icone(r.boutonPages.matiere(), portee, t.nom("menu.pages.nom", valeurs),
                t.lore("menu.pages.lore", valeurs)));
    }

    private void retirer(Reglages.Bouton b) {
        if (dessine[b.caseMenu()] != DECOR) {
            dessine[b.caseMenu()] = DECOR;
            inventaire.setItem(b.caseMenu(), decor(r.decor));
        }
    }

    private static final Object DECOR = new Object();

    private void objet(int caseMenu, ItemStack o) {
        if (dessine[caseMenu] == o && (o != null || inventaire.getItem(caseMenu) == null)) {
            return;
        }
        dessine[caseMenu] = o;
        inventaire.setItem(caseMenu, o);
    }

    /** Icône d'un bouton : refaite seulement si son texte, sa matière ou ses valeurs ont changé. */
    private void icone(int caseMenu, Material m, int quantite, String cle, String nomLui, int secondes, String montant) {
        String signature = cle + '|' + m + '|' + quantite + '|' + nomLui + '|' + secondes + '|' + montant;
        if (signature.equals(dessine[caseMenu])) {
            return;
        }
        dessine[caseMenu] = signature;
        Textes t = echange.plugin.textes();
        Object[] valeurs = {"joueur", nomLui, "secondes", secondes, "montant", montant == null ? "" : montant};
        inventaire.setItem(caseMenu, icone(m, quantite, t.nom(cle + ".nom", valeurs), t.lore(cle + ".lore", valeurs)));
    }

    static ItemStack icone(Material m, int quantite, Component nom, List<Component> lore) {
        ItemStack o = new ItemStack(m, Math.max(1, Math.min(m.getMaxStackSize(), quantite)));
        ItemMeta meta = o.getItemMeta();
        meta.displayName(nom);
        meta.lore(lore.isEmpty() ? null : lore);
        o.setItemMeta(meta);
        return o;
    }

    static ItemStack decor(Material m) {
        ItemStack o = new ItemStack(m);
        ItemMeta meta = o.getItemMeta();
        meta.setHideTooltip(true);
        o.setItemMeta(meta);
        return o;
    }
}
