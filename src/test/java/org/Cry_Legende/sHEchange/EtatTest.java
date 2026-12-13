package org.Cry_Legende.sHEchange;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EtatTest {

    @Test
    void leCompteAReboursPartQuandLesDeuxSontPrets() {
        Etat e = new Etat();
        assertFalse(e.basculer(0, 4));
        assertFalse(e.decompte());
        assertTrue(e.basculer(1, 4));
        assertTrue(e.decompte());
        assertEquals(4, e.reste());
        assertFalse(e.seconde());
        assertFalse(e.seconde());
        assertFalse(e.seconde());
        assertTrue(e.seconde());
        assertFalse(e.decompte());
    }

    @Test
    void changerUneOffreRetireLEtatPretDesDeux() {
        Etat e = new Etat();
        e.basculer(0, 4);
        e.basculer(1, 4);
        assertTrue(e.offreChangee());
        assertFalse(e.pret(0));
        assertFalse(e.pret(1));
        assertFalse(e.decompte());
        assertFalse(e.offreChangee());
    }

    @Test
    void nePlusEtrePretArreteLeCompteARebours() {
        Etat e = new Etat();
        e.basculer(0, 4);
        e.basculer(1, 4);
        assertFalse(e.basculer(1, 4));
        assertFalse(e.decompte());
        assertTrue(e.pret(0));
        assertFalse(e.seconde());
    }
}
