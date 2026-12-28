package com.skillquest.sandbox.ai;

import java.util.Locale;

/**
 * Indices "par regles" : utilises quand le modele IA est arrete ou desactive.
 * Ils analysent le message d'erreur et la difference entre sortie obtenue et attendue.
 * Aucun ne donne la solution : ils orientent l'apprenant.
 */
public final class RuleBasedHints {

    private RuleBasedHints() {
    }

    public static String hint(HintContext c) {
        if (c.allPassed()) {
            return "Tous les tests passent, bravo ! Pour aller plus loin : relis ton code pour le rendre plus lisible "
                    + "(noms de variables, fonctions courtes) et demande-toi s'il reste rapide avec de tres grandes entrees.";
        }
        String log = c.errorLog() == null ? "" : c.errorLog();
        String lower = log.toLowerCase(Locale.ROOT);

        if (lower.startsWith("temps limite")) {
            return "Ton programme depasse le temps autorise. Cherche une boucle qui ne se termine jamais "
                    + "(condition d'arret jamais vraie, compteur jamais incremente) ou une lecture d'entree qui attend "
                    + "des donnees qui n'arrivent pas.";
        }
        if (lower.startsWith("memoire depassee") || lower.contains("outofmemoryerror") || lower.contains("memoryerror")) {
            return "Ton programme utilise trop de memoire. Verifie que tu ne remplis pas une liste ou une chaine "
                    + "dans une boucle sans fin, et evite de garder en memoire des donnees dont tu n'as plus besoin.";
        }
        String error = errorHint(lower);
        if (error != null) {
            return error;
        }
        if (c.failedTestHidden()) {
            return c.passedTests() + "/" + c.totalTests() + " tests passent, mais un test cache echoue. "
                    + "Pense aux cas limites : 0, nombres negatifs, entree vide, tres grands nombres, valeurs en double.";
        }
        return outputHint(c.expectedOutput(), c.actualOutput());
    }

    private static String errorHint(String log) {
        if (log.contains("should be declared in a file named")) {
            return "En Java, la classe publique doit s'appeler Main (fichier Main.java). Renomme ta classe en 'public class Main'.";
        }
        if (log.contains("cannot find symbol")) {
            return "Le compilateur ne connait pas un nom que tu utilises : variable non declaree, faute de frappe, "
                    + "ou import manquant (par exemple java.util.Scanner). Regarde la ligne indiquee dans l'erreur.";
        }
        if (log.contains("';' expected") || log.contains("syntaxerror") || log.contains("unexpected token")) {
            return "Erreur de syntaxe : il manque probablement un point-virgule, une parenthese, une accolade "
                    + "ou des guillemets. Regarde la ligne indiquee et celle juste avant.";
        }
        if (log.contains("indentationerror")) {
            return "Erreur d'indentation Python : les lignes d'un meme bloc doivent avoir exactement le meme decalage "
                    + "(n'utilise pas a la fois des tabulations et des espaces).";
        }
        if (log.contains("nosuchelementexception") || log.contains("eoferror")) {
            return "Ton programme essaie de lire plus de donnees que l'entree n'en contient. "
                    + "Compte combien de valeurs le test fournit et lis exactement ce nombre.";
        }
        if (log.contains("numberformatexception") || log.contains("invalid literal for int") || log.contains("valueerror")) {
            return "Une conversion en nombre echoue : l'entree contient peut-etre des espaces ou plusieurs valeurs sur la meme ligne. "
                    + "Pense a decouper la ligne (split) et a enlever les espaces (trim / strip).";
        }
        if (log.contains("arrayindexoutofbounds") || log.contains("indexerror") || log.contains("index out of")) {
            return "Tu accedes a une case qui n'existe pas dans un tableau ou une liste. Verifie les bornes de tes boucles : "
                    + "le dernier indice est longueur - 1.";
        }
        if (log.contains("nullpointerexception") || log.contains("cannot read properties of undefined")
                || log.contains("nonetype")) {
            return "Tu utilises une valeur vide (null / None / undefined). Verifie qu'elle est bien initialisee avant de t'en servir.";
        }
        if (log.contains("nameerror") || log.contains("referenceerror") || log.contains("is not defined")) {
            return "Un nom n'est pas defini : faute de frappe, ou variable utilisee avant d'etre creee.";
        }
        if (log.contains("zerodivisionerror") || log.contains("arithmeticexception")) {
            return "Division par zero : traite a part le cas ou le diviseur vaut 0.";
        }
        if (!log.isBlank() && !log.equals("sortie incorrecte") && !log.equals("test cache echoue")) {
            return "Ton programme s'arrete sur une erreur. Lis la premiere ligne du message d'erreur : elle indique "
                    + "le type d'erreur et la ligne concernee.";
        }
        return null;
    }

    private static String outputHint(String expected, String actual) {
        String exp = expected == null ? "" : expected.strip();
        String act = actual == null ? "" : actual.strip();
        if (act.isEmpty()) {
            return "Ton programme n'affiche rien. N'oublie pas d'afficher le resultat "
                    + "(System.out.println, print ou console.log).";
        }
        if (exp.equalsIgnoreCase(act)) {
            return "Le resultat est presque bon : seules les majuscules / minuscules different. Compare lettre par lettre.";
        }
        if (exp.replaceAll("\\s+", "").equals(act.replaceAll("\\s+", ""))) {
            return "Les valeurs sont bonnes mais les espaces ou les retours a la ligne different. "
                    + "Respecte exactement le format attendu.";
        }
        if (act.contains(exp)) {
            return "La bonne reponse apparait dans ta sortie, mais tu affiches aussi autre chose "
                    + "(message, texte de debug, invite de saisie). Affiche uniquement le resultat.";
        }
        if (isNumber(exp) && isNumber(act)) {
            return "Tu obtiens " + act + " au lieu de " + exp + ". Refais le calcul a la main sur l'exemple, "
                    + "et verifie les types (division entiere, depassement d'un int) et l'ordre des operations.";
        }
        long expLines = exp.lines().count();
        long actLines = act.lines().count();
        if (expLines != actLines) {
            return "Le nombre de lignes affichees n'est pas le bon (" + actLines + " au lieu de " + expLines + "). "
                    + "Verifie tes boucles et tes println.";
        }
        return "La sortie ne correspond pas a celle attendue. Deroule ton programme a la main avec l'entree du test, "
                + "ligne par ligne, et compare chaque valeur intermediaire.";
    }

    private static boolean isNumber(String s) {
        return s.matches("-?\\d+(\\.\\d+)?");
    }
}
