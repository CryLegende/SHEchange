package org.Cry_Legende.sHEchange;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Cases d'offre : chaque opération déplace des quantités sans en créer ni en perdre. */
class OffreTest {

    /** Faux objet : un type, une quantité, une taille de pile. */
    record Faux(String type, int n, int max) {
    }

    static final Offre.Objets<Faux> OBJETS = new Offre.Objets<>() {
        @Override
        public int quantite(Faux o) {
            return o.n();
        }

        @Override
        public int pileMax(Faux o) {
            return o.max();
        }

        @Override
        public boolean pareils(Faux a, Faux b) {
            return a.type().equals(b.type()) && a.max() == b.max();
        }

        @Override
        public Faux copie(Faux o, int q) {
            return new Faux(o.type(), q, o.max());
        }
    };

    static Faux f(String t, int n) {
        return new Faux(t, n, t.startsWith("epee") ? 1 : t.startsWith("perle") ? 16 : 64);
    }

    static int n(Faux o) {
        return o == null ? 0 : o.n();
    }

    @Test
    void poserDansUneCaseVidePuisCompleter() {
        Offre<Faux> o = new Offre<>(3, OBJETS);
        assertNull(o.poser(0, f("pierre", 40), 40));
        Faux reste = o.poser(0, f("pierre", 40), 40);
        assertEquals(64, o.objet(0).n());
        assertEquals(16, reste.n());
        assertEquals(64, o.total());
    }

    @Test
    void poserSurUnAutreObjetNeTouchePasLaPile() {
        Offre<Faux> o = new Offre<>(1, OBJETS);
        o.poser(0, f("pierre", 10), 10);
        Faux pile = f("terre", 5);
        assertSame(pile, o.poser(0, pile, 5));
        assertEquals(10, o.total());
    }

    @Test
    void poserUnSeul() {
        Offre<Faux> o = new Offre<>(1, OBJETS);
        Faux reste = o.poser(0, f("pierre", 10), 1);
        assertEquals(1, o.objet(0).n());
        assertEquals(9, reste.n());
    }

    @Test
    void prendreToutMoitieUn() {
        Offre<Faux> o = new Offre<>(1, OBJETS);
        o.poser(0, f("pierre", 9), 9);
        assertEquals(5, o.prendre(0, 5).n());
        assertEquals(4, o.objet(0).n());
        assertEquals(1, o.prendre(0, 1).n());
        assertEquals(3, o.prendre(0, 99).n());
        assertNull(o.objet(0));
        assertNull(o.prendre(0, 1));
    }

    @Test
    void echangerAvecLeCurseur() {
        Offre<Faux> o = new Offre<>(1, OBJETS);
        o.poser(0, f("pierre", 9), 9);
        Faux ancien = o.echanger(0, f("terre", 3));
        assertEquals("pierre", ancien.type());
        assertEquals(9, ancien.n());
        assertEquals("terre", o.objet(0).type());
        Faux tropGros = new Faux("epee", 2, 1);
        assertSame(tropGros, o.echanger(0, tropGros));
        assertEquals("terre", o.objet(0).type());
    }

    @Test
    void ajouterCompleteLesPilesPuisRemplitLesCasesVides() {
        Offre<Faux> o = new Offre<>(3, OBJETS);
        o.poser(1, f("pierre", 60), 60);
        assertEquals(64 + 64 + 4, o.place(f("pierre", 500)));
        Faux reste = o.ajouter(f("pierre", 100));
        assertNull(reste);
        assertEquals(64, o.objet(1).n());
        assertEquals(64, o.objet(0).n());
        assertEquals(32, o.objet(2).n());
        Faux trop = o.ajouter(f("pierre", 100));
        assertEquals(68, trop.n());
        assertEquals(192, o.total());
    }

    @Test
    void ajouterDesObjetsNonEmpilables() {
        Offre<Faux> o = new Offre<>(2, OBJETS);
        assertNull(o.ajouter(f("epee", 1)));
        assertNull(o.ajouter(f("epee", 1)));
        assertEquals(0, o.place(f("epee", 1)));
        assertEquals(1, o.ajouter(f("epee", 1)).n());
    }

    @Test
    void viderRendToutEtVideLOffre() {
        Offre<Faux> o = new Offre<>(3, OBJETS);
        o.poser(0, f("pierre", 10), 10);
        o.poser(2, f("perle", 16), 16);
        List<Faux> tout = o.vider();
        assertEquals(26, tout.stream().mapToInt(Faux::n).sum());
        assertTrue(o.vide());
        assertTrue(o.vider().isEmpty());
    }

    @Test
    void remettreRefuseUneCaseOccupee() {
        Offre<Faux> o = new Offre<>(1, OBJETS);
        o.poser(0, f("pierre", 1), 1);
        assertThrows(IllegalStateException.class, () -> o.remettre(0, f("pierre", 1)));
    }

    /**
     * Mille suites de gestes au hasard entre un inventaire, un curseur et l'offre : la quantité de chaque type d'objet
     * reste la même du début à la fin, et l'offre ne dépasse jamais la taille d'une pile par case.
     */
    @Test
    void aucunObjetNeSeCreeNiNeSePerd() {
        Random r = new Random(42);
        String[] types = {"pierre", "terre", "perle", "epee"};
        for (int essai = 0; essai < 1000; essai++) {
            Offre<Faux> o = new Offre<>(5, OBJETS);
            List<Faux> inventaire = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                Faux x = f(types[r.nextInt(types.length)], 1);
                inventaire.add(OBJETS.copie(x, 1 + r.nextInt(x.max())));
            }
            long avant = total(inventaire, null, o);
            Faux curseur = null;
            for (int pas = 0; pas < 60; pas++) {
                int c = r.nextInt(5);
                switch (r.nextInt(6)) {
                    case 0 -> { // ramasser une pile de l'inventaire au curseur
                        if (curseur == null && !inventaire.isEmpty()) {
                            curseur = inventaire.remove(r.nextInt(inventaire.size()));
                        }
                    }
                    case 1 -> { // poser tout ou un
                        if (curseur != null) {
                            curseur = o.poser(c, curseur, r.nextBoolean() ? 1 : curseur.n());
                        }
                    }
                    case 2 -> { // prendre au curseur
                        if (curseur == null) {
                            int q = n(o.objet(c));
                            curseur = o.prendre(c, r.nextBoolean() ? q : (q + 1) / 2);
                        }
                    }
                    case 3 -> { // échanger
                        if (curseur != null && o.objet(c) != null) {
                            curseur = o.echanger(c, curseur);
                        }
                    }
                    case 4 -> { // maj-clic depuis l'inventaire
                        if (!inventaire.isEmpty()) {
                            int i = r.nextInt(inventaire.size());
                            Faux pile = inventaire.get(i);
                            int place = o.place(pile);
                            if (place > 0) {
                                assertNull(o.ajouter(OBJETS.copie(pile, place)));
                                if (pile.n() - place > 0) {
                                    inventaire.set(i, OBJETS.copie(pile, pile.n() - place));
                                } else {
                                    inventaire.remove(i);
                                }
                            }
                        }
                    }
                    default -> { // maj-clic sur une case : retour à l'inventaire
                        Faux pris = o.prendre(c, Integer.MAX_VALUE);
                        if (pris != null) {
                            inventaire.add(pris);
                        }
                    }
                }
                assertEquals(avant, total(inventaire, curseur, o), "essai " + essai + ", geste " + pas);
                for (int i = 0; i < o.taille(); i++) {
                    Faux x = o.objet(i);
                    assertTrue(x == null || (x.n() >= 1 && x.n() <= x.max()), "pile hors limites : " + x);
                }
            }
        }
    }

    private static long total(List<Faux> inventaire, Faux curseur, Offre<Faux> o) {
        long t = n(curseur) + o.total();
        for (Faux x : inventaire) {
            t += x.n();
        }
        return t;
    }
}
