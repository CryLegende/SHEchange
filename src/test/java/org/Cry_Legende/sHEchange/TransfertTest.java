package org.Cry_Legende.sHEchange;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** L'argent passe tout ou rien. */
class TransfertTest {

    private static Transfert.Issue argent(Banque b, double donne0, double donne1) {
        return Transfert.argent(b, donne0, donne1, e -> fail(e));
    }

    /** Fausse banque : deux soldes, et un mouvement refusé (ou en erreur) au choix, le n-ième. */
    static final class Banque implements Transfert.Banque {
        final double[] solde;
        int refuserLe = -1;
        int planterLe = -1;
        int mouvements;

        Banque(double a, double b) {
            solde = new double[]{a, b};
        }

        @Override
        public boolean solde(int c, double m) {
            return solde[c] >= m;
        }

        @Override
        public boolean retirer(int c, double m) {
            if (mouvements == planterLe) {
                mouvements++;
                throw new IllegalStateException("base injoignable");
            }
            if (mouvements++ == refuserLe || solde[c] < m) {
                return false;
            }
            solde[c] -= m;
            return true;
        }

        @Override
        public boolean deposer(int c, double m) {
            if (mouvements == planterLe) {
                mouvements++;
                throw new IllegalStateException("base injoignable");
            }
            if (mouvements++ == refuserLe) {
                return false;
            }
            solde[c] += m;
            return true;
        }
    }

    @Test
    void echangeDansLesDeuxSens() {
        Banque b = new Banque(1000, 500);
        assertEquals(Transfert.Issue.FAIT, argent(b, 300, 200));
        assertEquals(900, b.solde[0]);
        assertEquals(600, b.solde[1]);
    }

    @Test
    void argentInsuffisantRienNeBouge() {
        Banque b = new Banque(100, 500);
        assertEquals(Transfert.Issue.SOLDE_0, argent(b, 300, 0));
        assertEquals(Transfert.Issue.SOLDE_1, argent(b, 0, 600));
        assertEquals(0, b.mouvements);
        assertArrayEquals(new double[]{100, 500}, b.solde);
    }

    @Test
    void unRefusDeLaBanqueRemetToutCommeAvant() {
        for (int n = 0; n < 4; n++) {
            Banque b = new Banque(2_500_000, 1_000);
            b.refuserLe = n;
            assertEquals(Transfert.Issue.REFUS, argent(b, 2_500_000, 1_000), "refus au mouvement " + n);
            assertArrayEquals(new double[]{2_500_000, 1_000}, b.solde, "refus au mouvement " + n);
        }
    }

    /** L'économie lève une erreur au milieu : personne ne reste débité, et l'erreur est dite. */
    @Test
    void uneErreurDeLaBanqueRemetToutCommeAvant() {
        for (int n = 0; n < 4; n++) {
            Banque b = new Banque(2_500_000, 1_000);
            b.planterLe = n;
            List<RuntimeException> erreurs = new ArrayList<>();
            assertEquals(Transfert.Issue.REFUS, Transfert.argent(b, 2_500_000, 1_000, erreurs::add), "erreur au mouvement " + n);
            assertArrayEquals(new double[]{2_500_000, 1_000}, b.solde, "erreur au mouvement " + n);
            assertEquals(1, erreurs.size());
        }
    }

    @Test
    void rienAEchangerRienNeBouge() {
        Banque b = new Banque(10, 10);
        assertEquals(Transfert.Issue.FAIT, argent(b, 0, 0));
        assertEquals(0, b.mouvements);
    }
}
