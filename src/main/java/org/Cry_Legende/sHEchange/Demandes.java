package org.Cry_Legende.sHEchange;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Demandes d'échange en attente de réponse, rangées par joueur qui les reçoit. Une demande expirée ne compte plus,
 * même si sa tâche d'expiration n'est pas encore passée. Les heures sont celles de System.nanoTime().
 */
final class Demandes {

    record Demande(UUID de, String nomDe, UUID a, String nomA, long expire) {
        boolean active(long maintenant) {
            return maintenant - expire < 0;
        }
    }

    private final Map<UUID, Map<UUID, Demande>> parCible = new ConcurrentHashMap<>();

    /** Note une demande (remplace une demande plus ancienne entre les deux mêmes joueurs). */
    synchronized Demande ajouter(UUID de, String nomDe, UUID a, String nomA, long maintenant, long dureeNanos) {
        Demande d = new Demande(de, nomDe, a, nomA, maintenant + dureeNanos);
        parCible.computeIfAbsent(a, k -> new LinkedHashMap<>()).put(de, d);
        return d;
    }

    /** La demande de « de » à « a », si elle est encore valable. */
    synchronized Demande trouver(UUID de, UUID a, long maintenant) {
        Map<UUID, Demande> m = parCible.get(a);
        Demande d = m == null ? null : m.get(de);
        return d != null && d.active(maintenant) ? d : null;
    }

    /** Les demandes valables reçues par ce joueur, de la plus ancienne à la plus récente. */
    synchronized List<Demande> recues(UUID a, long maintenant) {
        List<Demande> out = new ArrayList<>();
        Map<UUID, Demande> m = parCible.get(a);
        if (m != null) {
            for (Demande d : m.values()) {
                if (d.active(maintenant)) {
                    out.add(d);
                }
            }
        }
        return out;
    }

    /** Retire cette demande précise. Rend faux si elle n'est plus là (déjà acceptée, refusée ou remplacée). */
    synchronized boolean retirer(Demande d) {
        Map<UUID, Demande> m = parCible.get(d.a());
        if (m == null || m.get(d.de()) != d) {
            return false;
        }
        m.remove(d.de());
        if (m.isEmpty()) {
            parCible.remove(d.a());
        }
        return true;
    }

    /** Oublie toutes les demandes envoyées ou reçues par ce joueur (départ, début d'un échange). */
    synchronized void oublier(UUID joueur) {
        parCible.remove(joueur);
        parCible.values().removeIf(m -> {
            m.remove(joueur);
            return m.isEmpty();
        });
    }

    synchronized void vider() {
        parCible.clear();
    }

    synchronized int nombre() {
        int n = 0;
        for (Map<UUID, Demande> m : parCible.values()) {
            n += m.size();
        }
        return n;
    }
}
