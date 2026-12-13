package org.Cry_Legende.sHEchange;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** L'argent passe tout ou rien. */
class TransfertTest {

    /** Fausse banque : deux soldes, et un mouvement refusé au choix (le n-ième). */
    static final class Banque implements Transfert.Banque {
        final double[] solde;
        int refuserLe = -1;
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
            if (mouvements++ == refuserLe || solde[c] < m) {
                return false;
            }
            solde[c] -= m;
            return true;
        }

        @Override
        public boolean deposer(int c, double m) {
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
        assertEquals(Transfert.Issue.FAIT, Transfert.argent(b, 300, 200));
        assertEquals(900, b.solde[0]);
        assertEquals(600, b.solde[1]);
    }

    @Test
    void argentInsuffisantRienNeBouge() {
        Banque b = new Banque(100, 500);
        assertEquals(Transfert.Issue.SOLDE_0, Transfert.argent(b, 300, 0));
        assertEquals(Transfert.Issue.SOLDE_1, Transfert.argent(b, 0, 600));
        assertEquals(0, b.mouvements);
        assertArrayEquals(new double[]{100, 500}, b.solde);
    }

    @Test
    void unRefusDeLaBanqueRemetToutCommeAvant() {
        for (int n = 0; n < 4; n++) {
            Banque b = new Banque(2_500_000, 1_000);
            b.refuserLe = n;
            assertEquals(Transfert.Issue.REFUS, Transfert.argent(b, 2_500_000, 1_000), "refus au mouvement " + n);
            assertArrayEquals(new double[]{2_500_000, 1_000}, b.solde, "refus au mouvement " + n);
        }
    }

    @Test
    void rienAEchangerRienNeBouge() {
        Banque b = new Banque(10, 10);
        assertEquals(Transfert.Issue.FAIT, Transfert.argent(b, 0, 0));
        assertEquals(0, b.mouvements);
    }
}
