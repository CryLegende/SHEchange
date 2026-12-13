package org.Cry_Legende.sHEchange;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DemandesTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();

    @Test
    void uneDemandeExpireAprèsSonDelai() {
        Demandes d = new Demandes();
        d.ajouter(a, "A", b, "B", 0, 60);
        assertNotNull(d.trouver(a, b, 59));
        assertNull(d.trouver(a, b, 60));
        assertTrue(d.recues(b, 61).isEmpty());
        assertNull(d.trouver(b, a, 1), "une demande ne vaut que dans un sens");
    }

    @Test
    void retirerUneSeuleFois() {
        Demandes d = new Demandes();
        Demandes.Demande x = d.ajouter(a, "A", b, "B", 0, 60);
        assertTrue(d.retirer(x));
        assertFalse(d.retirer(x));
        Demandes.Demande y = d.ajouter(a, "A", b, "B", 0, 60);
        Demandes.Demande z = d.ajouter(a, "A", b, "B", 1, 60);
        assertFalse(d.retirer(y), "remplacée par une demande plus récente");
        assertTrue(d.retirer(z));
    }

    @Test
    void oublierUnJoueurRetireCeQuIlEnvoieEtCeQuIlRecoit() {
        Demandes d = new Demandes();
        d.ajouter(a, "A", b, "B", 0, 60);
        d.ajouter(c, "C", b, "B", 0, 60);
        d.ajouter(b, "B", c, "C", 0, 60);
        assertEquals(2, d.recues(b, 1).size());
        d.oublier(b);
        assertTrue(d.recues(b, 1).isEmpty());
        assertTrue(d.recues(c, 1).isEmpty());
        assertEquals(0, d.nombre());
    }
}
