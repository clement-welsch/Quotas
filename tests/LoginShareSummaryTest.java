package fr.widget.quotas;

public final class LoginShareSummaryTest {
    public static void main(String[] args) {
        verify(LoginShareSummary.Language.EN, "Quotas Codex sign-in summary", ": ", "yes", "no",
                new String[]{"Code received", "Browser opened", "Returned to Quotas",
                        "Engine confirmed", "Account recognized"});
        verify(LoginShareSummary.Language.FR, "Résumé de connexion Codex dans Quotas", " : ", "oui", "non",
                new String[]{"Code reçu", "Navigateur ouvert", "Retour à Quotas",
                        "Moteur confirmé", "Compte reconnu"});
        if (LoginShareSummary.Language.forTag("fr") != LoginShareSummary.Language.FR
                || LoginShareSummary.Language.forTag("en") != LoginShareSummary.Language.EN
                || LoginShareSummary.Language.forTag("ru") != LoginShareSummary.Language.EN) {
            throw new AssertionError("Unexpected report language");
        }
        System.out.println("LoginShareSummaryTest passed (64 payload fixtures plus locale selection)");
    }

    private static void verify(LoginShareSummary.Language language, String header, String separator,
                               String yes, String no, String[] labels) {
        for (int mask = 0; mask < 32; mask++) {
            boolean[] flags = new boolean[5];
            for (int i = 0; i < flags.length; i++) flags[i] = (mask & (1 << i)) != 0;
            String value = LoginShareSummary.format(language, flags[0], flags[1], flags[2], flags[3], flags[4]);
            StringBuilder expected = new StringBuilder(header);
            for (int i = 0; i < flags.length; i++) {
                expected.append('\n').append(labels[i]).append(separator).append(flags[i] ? yes : no);
            }
            if (!expected.toString().equals(value)) throw new AssertionError("Unexpected shared text");
        }
    }
}
