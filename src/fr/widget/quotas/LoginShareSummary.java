package fr.widget.quotas;

/** Only accepts typed, non-identifying checkpoints, not raw strings or payloads. */
final class LoginShareSummary {
    enum Language {
        EN, FR;

        static Language forTag(String tag) {
            return "fr".equals(tag) ? FR : EN;
        }
    }

    private LoginShareSummary() {}

    static String format(Language language, boolean codeReceived, boolean browserOpened,
                         boolean foregroundReturned, boolean engineConfirmed, boolean accountRecognized) {
        if (language == Language.FR) {
            return "Résumé de connexion Codex dans Quotas"
                    + "\nCode reçu : " + answer(codeReceived, language)
                    + "\nNavigateur ouvert : " + answer(browserOpened, language)
                    + "\nRetour à Quotas : " + answer(foregroundReturned, language)
                    + "\nMoteur confirmé : " + answer(engineConfirmed, language)
                    + "\nCompte reconnu : " + answer(accountRecognized, language);
        }
        return "Quotas Codex sign-in summary"
                + "\nCode received: " + answer(codeReceived, language)
                + "\nBrowser opened: " + answer(browserOpened, language)
                + "\nReturned to Quotas: " + answer(foregroundReturned, language)
                + "\nEngine confirmed: " + answer(engineConfirmed, language)
                + "\nAccount recognized: " + answer(accountRecognized, language);
    }

    private static String answer(boolean value, Language language) {
        return language == Language.FR ? (value ? "oui" : "non") : (value ? "yes" : "no");
    }
}
