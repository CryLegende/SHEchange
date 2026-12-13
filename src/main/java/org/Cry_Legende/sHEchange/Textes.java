package org.Cry_Legende.sHEchange;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Textes de messages.yml, en MiniMessage (les codes &amp; et &amp;#RRGGBB sont acceptés aussi). Les préfixes de la
 * section « prefixes » s'écrivent &lt;succes&gt;, &lt;info&gt;, &lt;avertissement&gt; ou &lt;erreur&gt; en tête d'un
 * texte. Les valeurs se glissent avec {cle} ; un objet du jeu avec &lt;objet&gt;. Une clé absente du fichier du
 * serveur prend le texte du jar ; une clé laissée vide exprès n'affiche rien.
 */
final class Textes {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String[] PREFIXES = {"succes", "info", "avertissement", "erreur"};

    private static final int CACHE_MAX = 2000;

    private final YamlConfiguration yaml;
    private final Map<String, String> prefixes = new java.util.HashMap<>();
    /** Textes déjà lus (les composants ne changent jamais) : un menu redessiné ne relit pas ses textes. */
    private final Map<String, Component> lus = new java.util.concurrent.ConcurrentHashMap<>();

    Textes(YamlConfiguration yaml) {
        this.yaml = yaml;
        for (String p : PREFIXES) {
            prefixes.put("<" + p + ">", depuisLegacy(yaml.getString("prefixes." + p, "")));
        }
    }

    /** Texte brut d'une clé, valeurs glissées ({cle}, valeur, ...). La clé elle-même si elle n'existe nulle part. */
    String brut(String cle, Object... valeurs) {
        String t = yaml.getString(cle);
        return remplacer(t == null ? cle : t, valeurs);
    }

    /** Lignes d'une clé : liste YAML, ou texte coupé aux retours à la ligne. Vide si la clé est vide. */
    List<String> lignesBrutes(String cle, Object... valeurs) {
        List<String> out = new ArrayList<>();
        if (yaml.isList(cle)) {
            for (String l : yaml.getStringList(cle)) {
                out.add(remplacer(l, valeurs));
            }
            return out;
        }
        String t = yaml.getString(cle);
        if (t != null && !t.isEmpty()) {
            out.addAll(Arrays.asList(remplacer(t, valeurs).split("\n", -1)));
        }
        return out;
    }

    /** Le texte d'une clé en composant. */
    Component texte(String cle, Object... valeurs) {
        return lire(brut(cle, valeurs));
    }

    /** Le texte d'une clé avec un objet du jeu (ou tout autre composant) à la place de &lt;objet&gt;. */
    Component texte(String cle, Component objet, Object... valeurs) {
        return texte(cle, "objet", objet, valeurs);
    }

    /** Le texte d'une clé avec ce composant à la place de la balise &lt;balise&gt;. */
    Component texte(String cle, String balise, Component composant, Object... valeurs) {
        return lire(brut(cle, valeurs), Placeholder.component(balise, composant));
    }

    List<Component> lignes(String cle, Object... valeurs) {
        List<Component> out = new ArrayList<>();
        for (String l : lignesBrutes(cle, valeurs)) {
            out.add(lire(l));
        }
        return out;
    }

    /** Nom d'objet de menu : sans italique, sauf si le texte le demande. */
    Component nom(String cle, Object... valeurs) {
        return sansItalique(texte(cle, valeurs));
    }

    List<Component> lore(String cle, Object... valeurs) {
        List<Component> out = new ArrayList<>();
        for (Component c : lignes(cle, valeurs)) {
            out.add(sansItalique(c));
        }
        return out;
    }

    /** Envoie le texte (une ou plusieurs lignes) s'il n'est pas vide. */
    void envoyer(CommandSender cible, String cle, Object... valeurs) {
        if (cible == null) {
            return;
        }
        for (Component c : lignes(cle, valeurs)) {
            cible.sendMessage(c);
        }
    }

    Component lire(String texte, TagResolver... resolveurs) {
        if (resolveurs.length == 0) {
            Component c = lus.get(texte);
            if (c == null) {
                c = lireSansCache(texte);
                if (lus.size() >= CACHE_MAX) {
                    lus.clear();
                }
                lus.put(texte, c);
            }
            return c;
        }
        return lireSansCache(texte, resolveurs);
    }

    private Component lireSansCache(String texte, TagResolver... resolveurs) {
        String t = depuisLegacy(texte);
        for (Map.Entry<String, String> p : prefixes.entrySet()) {
            if (t.contains(p.getKey())) {
                t = t.replace(p.getKey(), p.getValue());
            }
        }
        return MM.deserialize(t, resolveurs);
    }

    static Component sansItalique(Component c) {
        return c.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    static String remplacer(String texte, Object... valeurs) {
        String out = texte;
        for (int i = 0; i + 1 < valeurs.length; i += 2) {
            out = out.replace("{" + valeurs[i] + "}", String.valueOf(valeurs[i + 1]));
        }
        return out;
    }

    /** Codes &amp; (et &amp;#RRGGBB) changés en balises MiniMessage ; un texte sans code reste tel quel. */
    static String depuisLegacy(String texte) {
        if (texte == null || texte.indexOf('&') < 0) {
            return texte == null ? "" : texte;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < texte.length(); i++) {
            char c = texte.charAt(i);
            if (c == '&' && i + 1 < texte.length()) {
                char k = Character.toLowerCase(texte.charAt(i + 1));
                if (k == '#' && i + 7 < texte.length() && texte.substring(i + 2, i + 8).matches("[0-9a-fA-F]{6}")) {
                    sb.append("<reset><#").append(texte, i + 2, i + 8).append('>');
                    i += 7;
                    continue;
                }
                String balise = switch (k) {
                    case '0' -> "<reset><black>";
                    case '1' -> "<reset><dark_blue>";
                    case '2' -> "<reset><dark_green>";
                    case '3' -> "<reset><dark_aqua>";
                    case '4' -> "<reset><dark_red>";
                    case '5' -> "<reset><dark_purple>";
                    case '6' -> "<reset><gold>";
                    case '7' -> "<reset><gray>";
                    case '8' -> "<reset><dark_gray>";
                    case '9' -> "<reset><blue>";
                    case 'a' -> "<reset><green>";
                    case 'b' -> "<reset><aqua>";
                    case 'c' -> "<reset><red>";
                    case 'd' -> "<reset><light_purple>";
                    case 'e' -> "<reset><yellow>";
                    case 'f' -> "<reset><white>";
                    case 'k' -> "<obfuscated>";
                    case 'l' -> "<bold>";
                    case 'm' -> "<strikethrough>";
                    case 'n' -> "<underlined>";
                    case 'o' -> "<italic>";
                    case 'r' -> "<reset>";
                    default -> null;
                };
                if (balise != null) {
                    sb.append(balise);
                    i++;
                    continue;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }
}
