package org.Cry_Legende.sHEchange;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PagesTest {

    /** En boucle dans les deux sens, comme l'objet des pages dans l'inventaire. */
    @Test
    void pageVoisine() {
        assertEquals(2, Pages.voisine(1, 3, true));
        assertEquals(3, Pages.voisine(2, 3, true));
        assertEquals(1, Pages.voisine(3, 3, true));
        assertEquals(3, Pages.voisine(1, 3, false));
        assertEquals(1, Pages.voisine(2, 3, false));
        assertEquals(2, Pages.voisine(3, 3, false));
        for (int n = 2; n <= 10; n++) {
            for (int p = 1; p <= n; p++) {
                assertEquals(p, Pages.voisine(Pages.voisine(p, n, true), n, false), p + "/" + n);
            }
        }
    }
}
