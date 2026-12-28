package com.skillquest.sandbox.ai;

import com.skillquest.sandbox.domain.ProgrammingLanguage;
import com.skillquest.sandbox.domain.SubmissionStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Indices par regles (utilises sans modele IA). mvn test */
class RuleBasedHintsTest {

    private static HintContext failed(String expected, String actual, String errorLog) {
        return new HintContext(ProgrammingLanguage.PYTHON, "print(1)", SubmissionStatus.FAILED, 2, 1,
                false, "2 3", expected, actual, errorLog);
    }

    @Test
    void sortieVideRappelleDAfficher() {
        assertTrue(RuleBasedHints.hint(failed("5", "", "Sortie incorrecte")).contains("n'affiche rien"));
    }

    @Test
    void differenceDeMajuscules() {
        assertTrue(RuleBasedHints.hint(failed("Bonjour", "bonjour", "Sortie incorrecte")).contains("majuscules"));
    }

    @Test
    void mauvaisNombre() {
        String hint = RuleBasedHints.hint(failed("5", "6", "Sortie incorrecte"));
        assertTrue(hint.contains("6 au lieu de 5"));
    }

    @Test
    void tempsLimite() {
        assertTrue(RuleBasedHints.hint(failed("5", "", "Temps limite depasse (2 s)")).contains("boucle"));
    }

    @Test
    void erreurJavaClasseMain() {
        String log = "Main.java:1: error: class Somme is public, should be declared in a file named Somme.java";
        assertTrue(RuleBasedHints.hint(failed("5", "", log)).contains("Main"));
    }

    @Test
    void testCacheSansDevoilerLeContenu() {
        HintContext c = new HintContext(ProgrammingLanguage.JAVA, "code", SubmissionStatus.FAILED, 4, 3,
                true, null, null, null, "Test cache echoue");
        String hint = RuleBasedHints.hint(c);
        assertTrue(hint.contains("cas limites"));
        assertTrue(hint.contains("3/4"));
    }

    @Test
    void lePromptNeContientPasLesDonneesDUnTestCache() {
        HintContext c = new HintContext(ProgrammingLanguage.JAVA, "class Main {}", SubmissionStatus.FAILED, 2, 1,
                true, null, null, null, "Sortie incorrecte");
        String prompt = AiHintService.prompt(c);
        assertTrue(prompt.contains("CACHE"));
        assertFalse(prompt.contains("Sortie attendue"));
        assertTrue(prompt.contains("Ne donne JAMAIS la solution complete"));
    }
}
